package bg.bulnao.trbg.m06.adapter.out.pdf;

import bg.bulnao.trbg.m06.domain.CertificateContent;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Реален рендер (без мокване на openhtmltopdf) — покрива само, че шаблонът/шрифтовете/QR-ът
 * действително произвеждат валиден, правилно оразмерен PDF с всички заместени данни, не
 * ловят се фини CSS/дизайн детайли (визуална проверка е ръчна). */
class CertificatePdfRendererAdapterTest {

    private final CertificatePdfRendererAdapter adapter = new CertificatePdfRendererAdapter();

    @Test
    void renders_a4_landscape_pdf_with_all_placeholders_substituted() throws IOException {
        CertificateContent content = new CertificateContent(
                "Иван Тестов Драганов", "2605000010000012", "15.03.2026 г.", "26.08.2026 г.",
                "Външна политика, Правосъдие", "Министерство на външните работи",
                "http://192.0.2.10:8080/registry/2605000010000012");

        byte[] pdf = adapter.render(content);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            PDPage page = document.getPage(0);
            // 297mm x 210mm в PDF units (1/72 инч) — допуска малка закръгляваща разлика.
            assertThat(page.getMediaBox().getWidth()).isCloseTo(841.89f, org.assertj.core.data.Offset.offset(1f));
            assertThat(page.getMediaBox().getHeight()).isCloseTo(595.28f, org.assertj.core.data.Offset.offset(1f));

            // normalize whitespace/newlines — дългите факти (напр. "Сфери на дейност") се
            // пренасят на нов ред в тесните .fact блокчета, PDFTextStripper вкарва \n там.
            String text = new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
            assertThat(text).contains("Иван Тестов Драганов");
            assertThat(text).contains("2605000010000012");
            assertThat(text).contains("Външна политика, Правосъдие");
            assertThat(text).contains("УДОСТОВЕРЕНИЕ");
        }
    }

    @Test
    void renders_seal_widget_image_as_decodable_png() throws IOException {
        CertificateContent content = new CertificateContent(
                "Иван Тестов Драганов", "2605000010000012", "15.03.2026 г.", "26.08.2026 г.",
                "Външна политика, Правосъдие", "Министерство на външните работи",
                "http://192.0.2.10:8080/registry/2605000010000012");

        byte[] png = adapter.renderSealWidgetImage(content);

        assertThat(png).isNotEmpty();
        var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertThat(image).isNotNull();
        // Съответства на @page 75mm×20mm в seal-widget.html, при 72 DPI (1px=1pt изисквано от
        // PDVisibleSignDesigner — виж CertificatePdfSigner) — 75/25.4*72≈212px, 20/25.4*72≈57px.
        assertThat(image.getWidth()).isCloseTo(212, org.assertj.core.data.Offset.offset(2));
        assertThat(image.getHeight()).isCloseTo(57, org.assertj.core.data.Offset.offset(2));
    }

    /** Много области или дълго име избутваха номера, датата и статуса извън страницата. */
    @Test
    void the_registration_number_stays_on_the_first_page_whatever_the_lengths() throws IOException {
        String ministry = "Министерство на регионалното развитие и благоустройството";
        String longName = "Сдружение за развитие на гражданското общество и ".repeat(6).substring(0, 255);
        for (String name : new String[]{"Иван Петров Иванов", longName}) {
            for (int areas : new int[]{1, 2, 4, 8, 19, 300}) {
                String joined = String.join(", ", java.util.Collections.nCopies(areas, ministry));
                byte[] pdf = adapter.render(new CertificateContent(name, "2605000010000012", "15.03.2026 г.",
                        "26.08.2026 г.", joined, joined, "https://example.bg/registry/2605000010000012"));
                if (System.getProperty("cert.out") != null) {
                    java.nio.file.Files.write(java.nio.file.Path.of(System.getProperty("cert.out"),
                            name.length() + "-" + areas + ".pdf"), pdf);
                }
                try (PDDocument document = Loader.loadPDF(pdf)) {
                    PDFTextStripper first = new PDFTextStripper();
                    first.setEndPage(1);
                    assertThat(first.getText(document).replaceAll("\\s+", " ")).as("%d знака, %d области", name.length(), areas)
                            .contains("2605000010000012", "15.03.2026 г.", "Вписване");
                    float[] right = {0};
                    String all = new PDFTextStripper() {
                        @Override
                        protected void writeString(String s, java.util.List<org.apache.pdfbox.text.TextPosition> positions)
                                throws IOException {
                            positions.forEach(p -> right[0] = Math.max(right[0], p.getXDirAdj() + p.getWidthDirAdj()));
                            super.writeString(s, positions);
                        }
                    }.getText(document).replaceAll("\\s+", " ");
                    assertThat(right[0]).as("нищо извън дясното поле").isLessThan(805f);
                    assertThat(all.split("благоустройството", -1)).hasSize(2 * areas + 1);
                }
            }
        }
    }

    @Test
    void escapes_html_special_characters_in_names() throws IOException {
        CertificateContent content = new CertificateContent(
                "Alpha & Beta <ООД>", "2605000010000013", "15.03.2026 г.", "26.08.2026 г.",
                "Икономика", "Министерство на финансите",
                "http://192.0.2.10:8080/registry/2605000010000013");

        byte[] pdf = adapter.render(content);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Alpha & Beta <ООД>");
        }
    }
}
