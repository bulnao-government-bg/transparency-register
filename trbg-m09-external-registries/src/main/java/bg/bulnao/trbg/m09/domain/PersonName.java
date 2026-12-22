package bg.bulnao.trbg.m09.domain;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Име на физическо лице по данни на първичен регистър (на кирилица). Полетата
 * са опционални — първичните регистри връщат различни подмножества.
 */
public record PersonName(String given, String middle, String family) {

    private static final PersonName EMPTY = new PersonName(null, null, null);

    public static PersonName empty() {
        return EMPTY;
    }

    /**
     * Разбива пълно име ("Иван Петров Иванов") на съставки — ТР/БУЛСТАТ връщат
     * представляващите като един низ. 2 части → без бащино; 4+ → всичко след
     * бащиното е фамилно.
     */
    public static PersonName ofFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return EMPTY;
        }
        String[] p = fullName.trim().split("\\s+");
        return switch (p.length) {
            case 1 -> new PersonName(p[0], null, null);
            case 2 -> new PersonName(p[0], null, p[1]);
            default -> new PersonName(p[0], p[1], String.join(" ", Arrays.copyOfRange(p, 2, p.length)));
        };
    }

    public boolean isPresent() {
        return given != null || family != null;
    }

    public String fullName() {
        return Stream.of(given, middle, family)
                .filter(s -> s != null && !s.isBlank())
                .reduce((a, b) -> a + " " + b)
                .orElse("");
    }
}
