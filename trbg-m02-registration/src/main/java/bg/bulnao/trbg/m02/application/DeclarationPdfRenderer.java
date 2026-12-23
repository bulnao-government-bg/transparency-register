package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Рендира предварителния преглед на декларацията по чл. 5, ал. 7 от Наредба № Н-1
 * (Приложението) — официално оформен, чисто черно-бял документ (по нарочно решение —
 * без брандиране/цвят, виж дизайн разговора от 2026-08-20): печат горе-дясно (с дата в
 * него), заглавие, обобщение на ВСИЧКИ въведени в стъпка 1 данни (таблицата "Въведена
 * информация" е единственото място, което ги изрежда — декларативният текст под нея само
 * посочва декларатора и препраща към таблицата, не я преповтаря — изрично решение) и
 * placeholder за електронния подпис на декларатора долу.
 *
 * <p>Никъде не се показват сурови номенклатурни кодове (TYPEID/POLICYAREAS/AREAOFINTEREST/
 * ACTTYPE) — само описанията им, резолвирани през {@link NomenclatureLookup} (М11).
 *
 * <p>Печатът е dev-mock — визуален блок, НЕ криптографски PAdES подпис (няма истински
 * сертификат/private key в проекта, виж класовия javadoc на {@link DeclarationPreviewService}).
 *
 * <p>Ползва вграден Noto Sans шрифт (OFL лиценз, {@code src/main/resources/fonts/}), защото
 * стандартните 14 PDF шрифта (Helvetica и т.н.) НЕ покриват кирилица; няма отделен bold файл
 * (не открихме статична bold версия със свободен лиценз при първия опит) — получер текст се
 * симулира с двойно изчертаване с малко хоризонтално отместление ("faux bold").
 */
final class DeclarationPdfRenderer {

    private static final String FONT_RESOURCE = "/fonts/NotoSans-Regular.ttf";
    private static final float MARGIN = 50f;
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float BOTTOM_LIMIT = MARGIN + 30f;
    private static final float SEAL_WIDTH = 210f;
    private static final float SEAL_HEIGHT = 62f;
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Sofia"));

    private DeclarationPdfRenderer() {
    }

    static byte[] render(RegistryRecord record, NomenclatureLookup nomenclature, Person signer) {
        try (PDDocument document = new PDDocument()) {
            PDFont font = loadFont(document);
            Writer writer = new Writer(document, font);

            writer.sealBox(record);
            writer.title("ДЕКЛАРАЦИЯ", "по чл. 5, ал. 7 от Наредба № Н-1 от 2026 г.", "за Регистъра за прозрачност");
            writer.spacer(10);

            writer.sectionHeading("Въведена информация");
            writeSummary(writer, record, nomenclature);
            writer.spacer(16);

            writer.paragraph(declarationText(record, nomenclature, signer), 11, 1.35f, false);
            writer.spacer(10);
            writer.paragraph(
                    "Известно ми е, че за деклариране на неверни обстоятелства нося наказателна отговорност "
                            + "по чл. 313, ал. 1 от Наказателния кодекс.",
                    11, 1.35f, true);
            writer.spacer(28);

            writer.signatureBox(signer);
            writer.close();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
        }
    }

    /** Заявление-декларация за заличаване на вписването (чл. 16, ал. 1 ЗППИ; чл. 8, ал. 1 от
     * Наредбата) — обща формулировка, договорена в docs/deregistration.md. Датата на печата е
     * датата на декларацията (= датата на преустановяване). */
    static byte[] renderDeregistration(RegistryRecord record, NomenclatureLookup nomenclature, Person signer) {
        try (PDDocument document = new PDDocument()) {
            PDFont font = loadFont(document);
            Writer writer = new Writer(document, font);

            writer.sealBox(record);
            writer.title("ЗАЯВЛЕНИЕ-ДЕКЛАРАЦИЯ", "за заличаване на вписването в Регистъра за прозрачност",
                    "по чл. 16, ал. 1 ЗППИ и чл. 8, ал. 1 от Наредба № Н-1 от 2026 г.");
            writer.spacer(10);

            writer.sectionHeading("Партида");
            writer.row("Регистрационен номер", record.registrationNumber().map(RegistrationNumber::value).orElse("—"), 0);
            writer.row("Представител на интереси", record.particulars().displayName(), 0);
            writer.row("Възложител", record.principal().map(p -> principalLabel(p, nomenclature))
                    .orElse("Без възложител"), 0);
            writer.spacer(16);

            writer.paragraph(deregistrationText(record, nomenclature, signer), 11, 1.35f, false);
            writer.spacer(10);
            writer.paragraph("Желая вписването по горепосочената партида да бъде заличено на основание чл. 16, "
                    + "ал. 1 от Закона за прозрачност при представителство на интереси и чл. 8, ал. 1 от "
                    + "Наредба № Н-1 от 8 юли 2026 г. за Регистъра за прозрачност.", 11, 1.35f, false);
            writer.spacer(10);
            writer.paragraph("Известна ми е отговорността по чл. 313 от Наказателния кодекс за деклариране "
                    + "на неверни данни.", 11, 1.35f, true);
            writer.spacer(28);

            writer.signatureBox(signer);
            writer.close();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new DomainException("Неуспешно генериране на PDF на заявлението за заличаване.");
        }
    }

    private static String deregistrationText(RegistryRecord record, NomenclatureLookup nomenclature, Person signer) {
        String idLabel = nomenclature.describe(NomenclatureType.TYPEID, signer.identifierType()) + " " + signer.identifier();
        boolean legal = record.particulars() instanceof LegalEntityParticulars;
        String capacity = legal ? "законен представител на " + record.particulars().displayName() : "лично";
        String subject = legal ? "представляваното от мен юридическо лице е преустановило" : "съм преустановил(а)";
        String scope = record.principal()
                .map(p -> "по отношение на възложителя " + principalName(p))
                .orElse("без възложител");
        return "Долуподписаният/ата " + signer.fullName() + ", " + idLabel + ", в качеството си на " + capacity
                + ", във връзка с партида № " + record.registrationNumber().map(RegistrationNumber::value).orElse("—")
                + " в Регистъра за прозрачност, ДЕКЛАРИРАМ, че " + subject
                + " дейността си по представителство на интереси " + scope
                + " и че в продължение на не по-малко от 6 месеца преди датата на тази декларация не са били "
                + "налице предпоставките по чл. 13, ал. 1 от Закона за прозрачност при представителство на интереси.";
    }

    private static String principalName(Principal principal) {
        return switch (principal) {
            case NaturalPersonPrincipal np -> np.person().fullName();
            case LegalEntityPrincipal lp -> lp.identity().companyName();
        };
    }

    private static PDFont loadFont(PDDocument document) throws IOException {
        try (InputStream in = DeclarationPdfRenderer.class.getResourceAsStream(FONT_RESOURCE)) {
            if (in == null) {
                throw new IOException("Липсва вграденият шрифт " + FONT_RESOURCE);
            }
            return PDType0Font.load(document, in);
        }
    }

    private static void writeSummary(Writer writer, RegistryRecord record, NomenclatureLookup nomenclature) {
        writer.row("Вид вписване",
                record.entryType() == EntryType.NATURAL_PERSON ? "Физическо лице" : "Юридическо лице", 0);
        if (record.particulars() instanceof NaturalPersonParticulars np) {
            writer.row("Самоличност", "", 0);
            writer.row("Вид идентификатор", nomenclature.describe(NomenclatureType.TYPEID, np.person().identifierType()), 1);
            writer.row("Идентификатор", np.person().identifier(), 1);
            writer.row("Имена", np.person().fullName(), 1);
            writer.row("Контакти", "", 0);
            writer.row("Е-поща", np.email(), 1);
            writer.row("Мобилен телефон", np.mobilePhone(), 1);
            writer.row("Брой ангажирани лица", np.numPersons().map(String::valueOf).orElse("—"), 1);
        } else if (record.particulars() instanceof LegalEntityParticulars lp) {
            writer.row("Самоличност", "", 0);
            writer.row("Наименование", lp.identity().companyName(), 1);
            writer.row("ЕИК/БУЛСТАТ", lp.identity().identifier(), 1);
            writer.row("Представляващ", "", 0);
            for (Person rep : lp.representatives()) {
                writer.row(nomenclature.describe(NomenclatureType.TYPEID, rep.identifierType()) + " " + rep.identifier(),
                        rep.fullName(), 1);
            }
            writer.row("Контакти", "", 0);
            writer.row("Е-поща", lp.email(), 1);
            writer.row("Мобилен телефон", lp.mobilePhone(), 1);
            writer.row("Брой ангажирани лица", String.valueOf(lp.numPersons()), 1);
        }
        writer.row("Сфери на дейност", nomenclature.describeAll(NomenclatureType.POLICYAREAS, record.policyAreas()), 0);
        writer.row("Област на интерес", nomenclature.describeAll(NomenclatureType.AREAOFINTEREST, record.areaOfInterest()), 0);

        if (!record.draftActs().isEmpty()) {
            writer.spacer(8);
            writer.draftActsTable(record.draftActs(), nomenclature);
            writer.spacer(4);
        }

        Optional<Principal> principal = record.principal();
        writer.row("Възмездност", principal.isPresent() ? "Възмездно" : "Безплатно", 0);
        if (principal.isPresent()) {
            writer.row("Тип на възложителя", principalLabel(principal.get(), nomenclature), 1);
        }
    }

    /** Всички въведени данни живеят в таблицата ("Въведена информация") — декларативният
     * текст само посочва кой декларира и препраща към нея ("въведената по-горе информация"),
     * не преповтаря съдържанието ѝ (изрично решение — виж разговора от 2026-08-20). */
    private static String principalLabel(Principal principal, NomenclatureLookup nomenclature) {
        if (principal instanceof NaturalPersonPrincipal npp) {
            String idTypeDesc = nomenclature.describe(NomenclatureType.TYPEID, npp.person().identifierType());
            return "Физическо лице — " + npp.person().fullName() + ", " + idTypeDesc + " " + npp.person().identifier();
        }
        LegalEntityPrincipal lep = (LegalEntityPrincipal) principal;
        return "Юридическо лице — " + lep.identity().companyName() + ", ЕИК/БУЛСТАТ " + lep.identity().identifier();
    }

    private static String declarationText(RegistryRecord record, NomenclatureLookup nomenclature, Person signer) {
        String name = signer.fullName();
        String idLabel = nomenclature.describe(NomenclatureType.TYPEID, signer.identifierType())
                + " " + signer.identifier();
        String capacity;
        if (record.particulars() instanceof NaturalPersonParticulars) {
            capacity = "физическо лице – представител на интереси";
        } else {
            capacity = "законен представител на юридическо лице – представител на интереси";
        }
        return "Аз, подписаният/ата " + name + ", " + idLabel + ", в качеството ми на " + capacity
                + " по смисъла на чл. 13, ал. 1 от Закона за прозрачност при представителство на интереси, "
                + "декларирам достоверността на въведената по-горе информация.";
    }

    /** Тънка обвивка около {@link PDPageContentStream} с ръчно word-wrap, page-break и
     * "faux bold" (двойно изчертаване — виж класовия javadoc). */
    private static final class Writer {
        private static final float COL_LABEL = 190f;
        private static final float ROW_HEIGHT = 16f;

        private final PDDocument document;
        private final PDFont font;
        private PDPageContentStream stream;
        private float y;

        Writer(PDDocument document, PDFont font) throws IOException {
            this.document = document;
            this.font = font;
            newPage();
        }

        private void newPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - MARGIN;
        }

        private void ensureSpace(float needed) throws IOException {
            if (y - needed < BOTTOM_LIMIT) {
                newPage();
            }
        }

        void close() throws IOException {
            stream.close();
        }

        void spacer(float height) {
            y -= height;
        }

        /** Печат горе-дясно, с дата — заменя отделно поле "Дата:" в дъното (изрично решение). */
        void sealBox(RegistryRecord record) {
            try {
                float boxX = PAGE_WIDTH - MARGIN - SEAL_WIDTH;
                float boxTop = PAGE_HEIGHT - MARGIN;
                stream.setLineWidth(1.2f);
                stream.addRect(boxX, boxTop - SEAL_HEIGHT, SEAL_WIDTH, SEAL_HEIGHT);
                stream.stroke();
                stream.setLineWidth(0.5f);
                stream.addRect(boxX + 3, boxTop - SEAL_HEIGHT + 3, SEAL_WIDTH - 6, SEAL_HEIGHT - 6);
                stream.stroke();
                float ty = boxTop - 16;
                ty = boxTextLine(boxX + 10, ty, "ЕЛЕКТРОНЕН ПЕЧАТ", 9, true);
                ty = boxTextLine(boxX + 10, ty, "Сметна палата на Република България", 8, false);
                ty = boxTextLine(boxX + 10, ty, "Дата: " + TIMESTAMP.format(Instant.now()), 8, false);
                boxTextLine(boxX + 10, ty, "Партида: " + record.id(), 7, false);
                // Курсорът за останалото съдържание тръгва под печата, не покрай него (в реда над
                // заглавието печатът е сам, за да не се сблъска с центрираното заглавие отдолу).
                y = boxTop - SEAL_HEIGHT - 20;
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        private float boxTextLine(float x, float ty, String text, float size, boolean bold) throws IOException {
            drawText(x, ty, text, size, bold);
            return ty - size - 4;
        }

        void title(String heading, String subtitle1, String subtitle2) {
            try {
                centeredLine(heading, 16, true);
                y -= 4;
                centeredLine(subtitle1, 11, false);
                centeredLine(subtitle2, 11, false);
                y -= 8;
                // Тънка хоризонтална линия под заглавието — визуално отделя letterhead-а от тялото.
                stream.setLineWidth(0.75f);
                stream.moveTo(MARGIN, y);
                stream.lineTo(PAGE_WIDTH - MARGIN, y);
                stream.stroke();
                y -= 14;
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        void sectionHeading(String text) {
            try {
                ensureSpace(20);
                drawText(MARGIN, y, text.toUpperCase(), 11, true);
                y -= 18;
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        /** Двуколонен ред "етикет — стойност" с тънка долна линия; {@code indent=1} за
         * вложените под-полета (напр. "Вид идентификатор" под "Самоличност"), {@code indent=0}
         * за групиращи/самостоятелни редове. Празна {@code value} (групиращ ред като
         * "Самоличност") пропуска долната линия — не носи собствена стойност за подчертаване.
         *
         * <p>Линията се чертае веднага под ПОСЛЕДНИЯ изчертан ред на стойността (малък отстъп
         * от 3pt), а не след пълния декремент на курсора — иначе застава твърде близо до
         * следващия ред и минава през буквите му (засечен визуален дефект от първата версия). */
        void row(String label, String value, int indent) {
            try {
                ensureSpace(ROW_HEIGHT);
                float labelX = MARGIN + indent * 16;
                boolean isGroupLabel = value == null || value.isBlank();
                drawText(labelX, y, label, 10, isGroupLabel);
                if (isGroupLabel) {
                    y -= ROW_HEIGHT;
                    return;
                }
                float lastLineY = y;
                for (String line : wrap(value, 10, PAGE_WIDTH - MARGIN - (MARGIN + COL_LABEL))) {
                    ensureSpace(ROW_HEIGHT);
                    drawText(MARGIN + COL_LABEL, y, line, 10, false);
                    lastLineY = y;
                    y -= ROW_HEIGHT;
                }
                stream.setLineWidth(0.25f);
                stream.moveTo(MARGIN, lastLineY - 3);
                stream.lineTo(PAGE_WIDTH - MARGIN, lastLineY - 3);
                stream.stroke();
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        void draftActsTable(List<DraftActReference> draftActs, NomenclatureLookup nomenclature) {
            try {
                float[] colWidths = {130, 80, 95, PAGE_WIDTH - 2 * MARGIN - 130 - 80 - 95};
                String[] headers = {"Вид на акта", "Идентификатор", "Линк", "Допълнителна информация"};
                ensureSpace(ROW_HEIGHT);
                float headerY = y;
                float x = MARGIN;
                for (int i = 0; i < headers.length; i++) {
                    drawText(x + 3, headerY, headers[i], 8, true);
                    x += colWidths[i];
                }
                y -= ROW_HEIGHT;
                stream.setLineWidth(0.5f);
                stream.moveTo(MARGIN, headerY - 3);
                stream.lineTo(PAGE_WIDTH - MARGIN, headerY - 3);
                stream.stroke();
                // Клетките се пренасят на няколко реда (не се отрязват с многоточие) — редът
                // става толкова висок, колкото най-многоредовата му клетка.
                float cellLine = 10f;
                for (DraftActReference d : draftActs) {
                    String[] cells = {
                            nomenclature.describe(NomenclatureType.ACTTYPE, d.actType()),
                            d.actId().orElse("—"), d.actLink().orElse("—"),
                            d.actDescription() == null || d.actDescription().isBlank() ? "—" : d.actDescription()};
                    List<List<String>> wrapped = new ArrayList<>();
                    int maxLines = 1;
                    for (int i = 0; i < cells.length; i++) {
                        List<String> lines = wrap(cells[i], 8, colWidths[i] - 6);
                        if (lines.isEmpty()) {
                            lines = List.of("—");
                        }
                        wrapped.add(lines);
                        maxLines = Math.max(maxLines, lines.size());
                    }
                    float rowHeight = maxLines * cellLine + 6;
                    ensureSpace(rowHeight);
                    // Ред по ред, а не клетка по клетка: по-висок от страницата ред продължава на следващата.
                    for (int li = 0; li < maxLines; li++) {
                        ensureSpace(cellLine);
                        x = MARGIN;
                        for (int i = 0; i < wrapped.size(); i++) {
                            if (li < wrapped.get(i).size()) {
                                drawText(x + 3, y, wrapped.get(i).get(li), 8, false);
                            }
                            x += colWidths[i];
                        }
                        y -= cellLine;
                    }
                    y -= 6;
                }
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        void paragraph(String text, float size, float lineHeightFactor, boolean bold) {
            try {
                for (String line : wrap(text, size, PAGE_WIDTH - 2 * MARGIN)) {
                    ensureSpace(size * lineHeightFactor + 2);
                    drawText(MARGIN, y, line, size, bold);
                    y -= size * lineHeightFactor;
                }
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        /** Placeholder за електронния подпис на декларатора — отделен от институционалния печат
         * горе-дясно; реален PAdES подпис на подписващия е бъдеща интеграция (dev-mock засега). */
        void signatureBox(Person signer) {
            try {
                ensureSpace(46);
                float boxWidth = 260f;
                float boxX = PAGE_WIDTH - MARGIN - boxWidth;
                drawText(boxX + 8, y - 14, "Подпис (електронен)", 9, true);
                String declarant = signer.fullName();
                drawText(boxX + 8, y - 28, declarant, 8, false);
                y -= 50;
            } catch (IOException e) {
                throw new DomainException("Неуспешно генериране на PDF преглед на декларацията.");
            }
        }

        /** Знаците извън шрифта иначе спират целия документ („No glyph for…“): стрелките и точките от Word
         * стават близък знак, невидимите се махат, останалите (емоджи) стават „?“. */
        private String printable(String text) {
            StringBuilder out = new StringBuilder();
            Normalizer.normalize(text, Normalizer.Form.NFC).codePoints().forEach(cp -> {
                String c = switch (cp) {
                    case 0x2192, 0x21D2, 0xF0E0 -> "->";
                    case 0x2190, 0x21D0 -> "<-";
                    case 0xF0B7, 0xF0A7, 0x25CF, 0x25AA -> "•";
                    default -> Character.getType(cp) == Character.FORMAT || (cp >= 0xFE00 && cp <= 0xFE0F)
                            ? "" : Character.toString(cp);
                };
                out.append(encodable(c) ? c : "?");
            });
            return out.toString();
        }

        private boolean encodable(String c) {
            try {
                font.encode(c);
                return true;
            } catch (IllegalArgumentException | IOException e) {
                return false;
            }
        }

        private void centeredLine(String text, float size, boolean bold) throws IOException {
            float width = font.getStringWidth(text) / 1000 * size;
            drawText((PAGE_WIDTH - width) / 2, y, text, size, bold);
            y -= size + 4;
        }

        /** "Faux bold" — двойно изчертаване с малко хоризонтално отместление (виж класовия
         * javadoc); не мести споделения {@code y} курсор — извикващият управлява подредбата. */
        private void drawText(float x, float ty, String text, float size, boolean bold) throws IOException {
            text = printable(text);
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(x, ty);
            stream.showText(text);
            stream.endText();
            if (bold) {
                stream.beginText();
                stream.setFont(font, size);
                stream.newLineAtOffset(x + 0.35f, ty);
                stream.showText(text);
                stream.endText();
            }
        }

        private List<String> wrap(String text, float fontSize, float maxWidth) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : printable(text.replaceAll("\\s+", " ")).split(" ")) {
                // Дума без интервали, по-широка от колоната (URL, дълъг идентификатор) — режем я по символи.
                // Ширините се събират знак по знак: премерване на остатъка за всеки знак е кубично време.
                if (font.getStringWidth(word) / 1000 * fontSize > maxWidth) {
                    if (!current.isEmpty()) {
                        lines.add(current.toString());
                        current = new StringBuilder();
                    }
                    int start = 0;
                    float width = 0;
                    for (int i = 0, next; i < word.length(); i = next) {
                        next = word.offsetByCodePoints(i, 1);
                        float w = font.getStringWidth(word.substring(i, next)) / 1000 * fontSize;
                        if (i > start && width + w > maxWidth) {
                            lines.add(word.substring(start, i));
                            start = i;
                            width = 0;
                        }
                        width += w;
                    }
                    word = word.substring(start);
                }
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (font.getStringWidth(candidate) / 1000 * fontSize > maxWidth && !current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(candidate);
                }
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
            }
            return lines;
        }
    }
}
