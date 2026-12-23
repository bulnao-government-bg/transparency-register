package bg.bulnao.trbg.m06.adapter.out.pdf;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m06.domain.CertificateContent;
import bg.bulnao.trbg.m06.port.out.RenderCertificatePdf;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Рендира удостоверението (Приложение А дизайн, одобрен в отделна Cowork сесия) до PDF —
 * HTML/CSS шаблонът се зарежда буквално от classpath ({@code certificate/template.html}) и
 * НЕ се пипа по същество тук (само substitution на плейсхолдъри) — дизайнът (цветове,
 * шрифтове, разположение) е одобрен, промени тук биха били визуална промяна, не техническа.
 *
 * <p>Шрифтовете (PT Serif, Montserrat) са self-hosted TTF ресурси (не Google Fonts CDN линк) —
 * мрежовата политика на production render хоста не е потвърдена никъде в проекта, затова не
 * се приема мълчаливо, че изходящ достъп би бил наличен по време на рендиране (виж
 * docs/CLAUDE_CODE_PROMPT-udostoverenie-predstavitel-na-interesi.md, т. 5 от "Стъпка 0").
 * Логото е {@code trbg-web-public/public/sp-mark.png} (единственият брандинг asset в проекта),
 * копирано тук — двата фронтенда вече не споделят assets помежду си (установена конвенция),
 * а бекендът не може да чете от директория на друг Maven модул по време на рендиране.
 */
@Component
public class CertificatePdfRendererAdapter implements RenderCertificatePdf {

    private static final String TEMPLATE_PATH = "/certificate/template.html";
    private static final String SEAL_WIDGET_TEMPLATE_PATH = "/certificate/seal-widget.html";
    private static final String LOGO_PATH = "/certificate/sp-mark.png";
    private static final String FONTS_DIR = "/certificate/fonts/";
    private static final int QR_SIZE_PX = 400;
    /* PDVisibleSignDesigner (виж CertificatePdfSigner) рисува изображението на печата 1px=1pt
       в PDF-а — НЕ го мащабира автоматично до заявената widget ширина/височина. При 300 DPI
       (по-висока разделителна способност от 72 pt/inch) изображението излиза physically ~4.17×
       по-голямо от предвидената 55×18mm кутия и прелива/показва се само ъглова част от него —
       емпирично установено (виж target/signed-preview.png при дебъгване). 72 DPI дава точно
       1px=1pt съответствие с физическия размер на widget-а — компромис с print sharpness,
       приет съзнателно заради тази конкретна API рамка. */
    private static final int SEAL_WIDGET_DPI = 72;
    /** Най-дългият списък (сфери или области), който се побира в карето си над QR кода и печата — два реда. */
    private static final int MAX_FACT_CHARS = 50;
    /** Над толкова знака името е с по-дребен шрифт. */
    private static final int MAX_LARGE_NAME_CHARS = 60;

    @Override
    public byte[] render(CertificateContent content) {
        try {
            String spheres = escape(content.spheresOfActivityJoined());
            String areas = escape(content.interestAreasJoined());
            boolean longName = content.fullNameOrEntityName().length() > MAX_LARGE_NAME_CHARS;
            boolean annex = longName || Math.max(spheres.length(), areas.length()) > MAX_FACT_CHARS;
            String html = loadTemplate(TEMPLATE_PATH)
                    .replace("{{NAME_CLASS}}", longName ? " long" : "")
                    .replace("{{AREA_FACTS}}", annex
                            ? fact("Сфери и области", "Вижте приложението на стр. 2")
                            : fact("Сфери на дейност", spheres) + fact("Области на интерес", areas))
                    .replace("{{ANNEX}}", !annex ? "" : "<div class=\"annex\"><h2>Приложение към удостоверение за "
                            + "вписване № " + escape(content.registrationNumber()) + "</h2><h3>Сфери на дейност</h3><p>"
                            + spheres + "</p><h3>Области на интерес</h3><p>" + areas + "</p></div>")
                    .replace("{{FULL_NAME_OR_ENTITY_NAME}}", escape(content.fullNameOrEntityName()))
                    .replace("{{REGISTRATION_NUMBER}}", escape(content.registrationNumber()))
                    .replace("{{REGISTRATION_DATE}}", escape(content.registrationDate()))
                    .replace("{{ISSUE_DATE}}", escape(content.issueDate()))
                    .replace("{{VERIFY_URL}}", escape(content.verifyUrl()))
                    .replace("{{QR_CODE_DATA_URI}}", qrDataUri(content.verifyUrl()));
            String logo = logoDataUri();
            html = html.replaceFirst("\\{\\{LOGO_ASSET_URL_OR_DATA_URI}}", java.util.regex.Matcher.quoteReplacement(watermarkDataUri()))
                    .replace("{{LOGO_ASSET_URL_OR_DATA_URI}}", logo);
            return renderPdf(html);
        } catch (IOException e) {
            throw new DomainException("Неуспешно генериране на PDF на удостоверението.");
        }
    }

    /** Интервалът накрая е нужен: между inline-block каретата иначе няма къде да се пренесе редът. */
    private static String fact(String label, String escapedValue) {
        return "<div class=\"fact\"><div class=\"k\">" + label + "</div><div class=\"v\">" + escapedValue
                + "</div></div> ";
    }

    @Override
    public byte[] renderSealWidgetImage(CertificateContent content) {
        try {
            String html = loadTemplate(SEAL_WIDGET_TEMPLATE_PATH)
                    .replace("{{ISSUE_DATE}}", escape(content.issueDate()));
            byte[] pdf = renderPdf(html);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                BufferedImage image = new PDFRenderer(document).renderImageWithDPI(0, SEAL_WIDGET_DPI);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(image, "PNG", out);
                return out.toByteArray();
            }
        } catch (IOException e) {
            throw new DomainException("Неуспешно генериране на изображението на печата.");
        }
    }

    private byte[] renderPdf(String html) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        registerFont(builder, "PTSerif-Regular.ttf", "PT Serif", 400, PdfRendererBuilder.FontStyle.NORMAL);
        registerFont(builder, "PTSerif-Bold.ttf", "PT Serif", 700, PdfRendererBuilder.FontStyle.NORMAL);
        registerFont(builder, "PTSerif-Italic.ttf", "PT Serif", 400, PdfRendererBuilder.FontStyle.ITALIC);
        registerFont(builder, "PTSerif-BoldItalic.ttf", "PT Serif", 700, PdfRendererBuilder.FontStyle.ITALIC);
        registerFont(builder, "Montserrat-Regular.ttf", "Montserrat", 400, PdfRendererBuilder.FontStyle.NORMAL);
        registerFont(builder, "Montserrat-Medium.ttf", "Montserrat", 500, PdfRendererBuilder.FontStyle.NORMAL);
        registerFont(builder, "Montserrat-SemiBold.ttf", "Montserrat", 600, PdfRendererBuilder.FontStyle.NORMAL);
        registerFont(builder, "Montserrat-Bold.ttf", "Montserrat", 700, PdfRendererBuilder.FontStyle.NORMAL);
        Document xhtml = new W3CDom().fromJsoup(Jsoup.parse(html));
        builder.withW3cDocument(xhtml, null);
        builder.toStream(out);
        builder.run();
        return out.toByteArray();
    }

    private void registerFont(PdfRendererBuilder builder, String fileName, String family, int weight,
                               PdfRendererBuilder.FontStyle style) {
        builder.useFont(() -> resource(FONTS_DIR + fileName), family, weight, style, true);
    }

    private static String loadTemplate(String path) throws IOException {
        try (InputStream in = resource(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String logoDataUri() throws IOException {
        try (InputStream in = resource(LOGO_PATH)) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
        }
    }

    /** openhtmltopdf не поддържа CSS {@code opacity} (виж класния коментар) — за да остане
     * .watermark визуално бледа, каквато е в одобрения дизайн, алфа канала се намалява директно
     * в пикселите на PNG-то тук, вместо да се разчита на CSS. */
    private static String watermarkDataUri() throws IOException {
        java.awt.image.BufferedImage source;
        try (InputStream in = resource(LOGO_PATH)) {
            source = ImageIO.read(in);
        }
        java.awt.image.BufferedImage faded = new java.awt.image.BufferedImage(
                source.getWidth(), source.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                int argb = source.getRGB(x, y);
                int alpha = (int) (((argb >>> 24) & 0xFF) * 0.05);
                faded.setRGB(x, y, (alpha << 24) | (argb & 0x00FFFFFF));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(faded, "PNG", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private static String qrDataUri(String verifyUrl) throws IOException {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(verifyUrl, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(MatrixToImageWriter.toBufferedImage(matrix), "PNG", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException e) {
            throw new IOException("Неуспешно генериране на QR код.", e);
        }
    }

    private static InputStream resource(String path) {
        InputStream in = CertificatePdfRendererAdapter.class.getResourceAsStream(path);
        if (in == null) {
            throw new UncheckedIOException(new IOException("Липсва ресурс " + path));
        }
        return in;
    }

    /** Плейсхолдърите се заместват в статичен HTML шаблон, не се сглобяват през темплейтинг
     * библиотека — единствената нужна защита е срещу счупване на маркъпа, ако дадено име/текст
     * съдържа HTML-специални символи (напр. фирма "Alpha & Beta" ООД). */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
