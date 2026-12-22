package bg.bulnao.trbg.m04.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Уникален регистрационен номер на срещата (чл. 10, ал. 2 от Наредбата) —
 * генерира се при подаване, публикува се в календара на страницата на органа.
 *
 * <p>Формат {@code ГГ-NNNNNNC} (напр. {@code 26-0000427}):
 * <ul>
 *   <li>{@code ГГ} — последните две цифри на годината на генериране;</li>
 *   <li>{@code NNNNNN} — пореден номер от {@code meeting_number_seq} (обща за всички
 *       години, без годишно нулиране; превърта се от 999999 на 1, виж V55);</li>
 *   <li>{@code C} — контролна цифра по алгоритъма на Damm върху 8-те цифри
 *       {@code ГГNNNNNN} — хваща всяка единична грешка и всяка размяна на съседни цифри.</li>
 * </ul>
 *
 * <p>Наследеният формат {@code СР-ГГГГ-NNNNNN} (до въвеждането на горния) остава валиден
 * завинаги — такива номера има в журнала (append-only) и в {@code previous_meeting_number};
 * приема се при четене/въвеждане, но вече не се генерира.
 */
public final class MeetingNumber {

    private static final Pattern FORMAT = Pattern.compile("^(\\d{2})-(\\d{6})(\\d)$");
    private static final Pattern LEGACY_FORMAT = Pattern.compile("^СР-\\d{4}-\\d{6}$");

    private static final int[][] DAMM = {
            {0, 3, 1, 7, 5, 9, 8, 6, 4, 2},
            {7, 0, 9, 2, 1, 5, 4, 8, 6, 3},
            {4, 2, 0, 6, 8, 7, 1, 3, 5, 9},
            {1, 7, 5, 0, 9, 8, 3, 4, 2, 6},
            {6, 1, 2, 3, 0, 4, 5, 9, 7, 8},
            {3, 6, 7, 4, 2, 0, 9, 5, 8, 1},
            {5, 8, 6, 9, 7, 2, 0, 1, 3, 4},
            {8, 9, 4, 5, 3, 6, 2, 0, 1, 7},
            {9, 4, 3, 8, 6, 1, 7, 2, 0, 5},
            {2, 5, 8, 1, 4, 3, 6, 7, 9, 0},
    };

    private final String value;

    private MeetingNumber(String value) {
        this.value = Objects.requireNonNull(value, "value");
        var m = FORMAT.matcher(value);
        if (m.matches()) {
            if (damm(m.group(1) + m.group(2)) != m.group(3).charAt(0) - '0') {
                throw new IllegalArgumentException("Невалиден номер на среща (грешна контролна цифра): " + value);
            }
        } else if (!LEGACY_FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Невалиден формат на номер на среща: " + value);
        }
    }

    public static MeetingNumber of(String value) {
        return new MeetingNumber(value);
    }

    public static MeetingNumber format(int year, long sequence) {
        if (sequence < 1 || sequence > 999_999) {
            throw new IllegalArgumentException("Поредният номер на среща трябва да е 1–999999: " + sequence);
        }
        String base = String.format("%02d%06d", year % 100, sequence);
        return new MeetingNumber(base.substring(0, 2) + "-" + base.substring(2) + damm(base));
    }

    static int damm(String digits) {
        int interim = 0;
        for (int i = 0; i < digits.length(); i++) {
            interim = DAMM[interim][digits.charAt(i) - '0'];
        }
        return interim;
    }

    public String value() {
        return value;
    }

    @Override
    public String toString() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MeetingNumber that)) return false;
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }
}
