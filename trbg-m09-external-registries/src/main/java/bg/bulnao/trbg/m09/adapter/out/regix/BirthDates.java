package bg.bulnao.trbg.m09.adapter.out.regix;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** Дата на раждане от ТР/БУЛСТАТ към ISO ({@code гггг-мм-дд}); непознат/невалиден вход → "". */
final class BirthDates {

    private static final DateTimeFormatter DOTTED = strict("dd.MM.uuuu");
    private static final DateTimeFormatter COMPACT = strict("uuuuMMdd");

    private BirthDates() {
    }

    private static DateTimeFormatter strict(String pattern) {
        return DateTimeFormatter.ofPattern(pattern).withResolverStyle(ResolverStyle.STRICT);
    }

    static String toIsoOrEmpty(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        try {
            if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                return LocalDate.parse(s.substring(0, 10)).toString();
            }
            if (s.matches("\\d{2}\\.\\d{2}\\.\\d{4}")) {
                return LocalDate.parse(s, DOTTED).toString();
            }
            if (s.matches("\\d{6}")) {
                // ГГММДД без век: 20xx, ако датата не е в бъдещето, иначе 19xx
                LocalDate d = LocalDate.parse("20" + s, COMPACT);
                return (d.isAfter(LocalDate.now()) ? d.minusYears(100) : d).toString();
            }
        } catch (DateTimeException e) {
            return "";
        }
        return "";
    }
}
