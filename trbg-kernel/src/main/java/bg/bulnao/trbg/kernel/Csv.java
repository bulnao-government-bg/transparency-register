package bg.bulnao.trbg.kernel;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Един ред CSV: кавички по RFC 4180 и защита от CSV injection. Excel изпълнява като формула
 * стойност, която започва с {@code = + - @}, табулация или CR, затова такава стойност получава
 * префикс {@code '}. Ползва се от отворените данни (М07, „,“) и от списъка за институциите
 * (М01, „;“). Окончанието на реда добавя извикващият.
 */
public final class Csv {

    private Csv() {
    }

    public static String row(char separator, String... values) {
        return Arrays.stream(values).map(v -> field(v, separator)).collect(Collectors.joining(String.valueOf(separator)));
    }

    static String field(String value, char separator) {
        String v = Objects.toString(value, "");
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.indexOf(separator) >= 0 || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
