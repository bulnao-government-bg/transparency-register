package bg.bulnao.trbg.m01.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Уникален регистров идентификатор (УРИ) на партида на представител на интереси —
 * генерира се при вписване (чл. 6, ал. 4 от Наредбата) по методиката от Приложение № 3
 * към чл. 11, ал. 5 от Наредбата за общите изисквания към информационните системи,
 * регистрите и електронните административни услуги (НОИИСРЕАУ). Непроменим след издаване.
 *
 * <p>Формат — 16 цифри, без разделители: {@code YY XXXX DDD NNNNNN C}
 * <ul>
 *   <li>{@code YY} (2 цифри) — последните две цифри на годината на генериране;</li>
 *   <li>{@code XXXX} (4 цифри) — код по Единната бюджетна класификация (ЕБК) на
 *       администрацията — собственик на регистъра (Сметна палата = 0500, виж
 *       {@code trbg.registry.ebk-code} в application.yml);</li>
 *   <li>{@code DDD} (3 цифри) — пореден ден в годината на генериране (001–366);</li>
 *   <li>{@code NNNNNN} (6 цифри) — пореден номер в рамките на системата (монотонна
 *       поредица, {@code registration_number_seq});</li>
 *   <li>{@code C} (1 цифра) — контролна цифра, изчислена по методиката от
 *       Приложение № 3: 15-цифрената основа ({@code YY+XXXX+DDD+NNNNNN}) се разделя
 *       на пет последователни 3-цифрени групи, сборът от групите по модул 10 дава
 *       контролната цифра. Пример от приложението: основа {@code 247500115002459}
 *       → групи 247+500+115+002+459=1323 → C=1323 mod 10=3 → УРИ
 *       {@code 2475001150024593}.</li>
 * </ul>
 */
public final class RegistrationNumber {

    private static final Pattern FORMAT = Pattern.compile("^\\d{16}$");
    private static final Pattern EBK_FORMAT = Pattern.compile("^\\d{4}$");

    private final String value;

    private RegistrationNumber(String value) {
        this.value = Objects.requireNonNull(value, "value");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Невалиден формат на регистров идентификатор (16 цифри по Приложение № 3 НОИИСРЕАУ): " + value);
        }
    }

    /** Приема вече генериран/съхранен УРИ (напр. при възстановяване на агрегата от базата). */
    public static RegistrationNumber of(String value) {
        return new RegistrationNumber(value);
    }

    /**
     * Генерира нов УРИ по методиката от Приложение № 3 към НОИИСРЕАУ.
     *
     * @param year      година на генериране — използват се последните ѝ 2 цифри
     * @param ebkCode   4-цифрен ЕБК код на администрацията — собственик на регистъра
     * @param dayOfYear пореден ден в годината на генериране (1–366)
     * @param sequence  пореден номер от монотонната поредица; ограничава се до последните
     *                  6 цифри (модул 1 000 000), тъй като форматът отделя точно 6 цифри за
     *                  него — поредицата се преизчислява всяка година чрез компонента {@code YY}
     */
    public static RegistrationNumber generate(int year, String ebkCode, int dayOfYear, long sequence) {
        Objects.requireNonNull(ebkCode, "ebkCode");
        if (!EBK_FORMAT.matcher(ebkCode).matches()) {
            throw new IllegalArgumentException("ЕБК кодът трябва да е точно 4 цифри: " + ebkCode);
        }
        if (dayOfYear < 1 || dayOfYear > 366) {
            throw new IllegalArgumentException("Денят в годината трябва да е между 1 и 366: " + dayOfYear);
        }
        if (sequence < 0) {
            throw new IllegalArgumentException("Поредният номер не може да е отрицателен: " + sequence);
        }
        long normalizedSequence = sequence % 1_000_000L;
        String base = "%02d%s%03d%06d".formatted(Math.floorMod(year, 100), ebkCode, dayOfYear, normalizedSequence);
        int checkDigit = checkDigit(base);
        return new RegistrationNumber(base + checkDigit);
    }

    /** Контролна цифра по Приложение № 3: сборът от петте 3-цифрени групи на 15-цифрената основа по модул 10. */
    private static int checkDigit(String base15) {
        if (base15.length() != 15) {
            throw new IllegalStateException("Основата за контролна цифра трябва да е точно 15 цифри: " + base15);
        }
        int sum = 0;
        for (int i = 0; i < 15; i += 3) {
            sum += Integer.parseInt(base15.substring(i, i + 3));
        }
        return sum % 10;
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
        if (!(o instanceof RegistrationNumber that)) return false;
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }
}
