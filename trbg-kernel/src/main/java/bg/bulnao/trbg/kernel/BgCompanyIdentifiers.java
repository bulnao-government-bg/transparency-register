package bg.bulnao.trbg.kernel;

import java.util.regex.Pattern;

/**
 * Проверка на контролната сума на ЕИК/БУЛСТАТ (9-цифрен основен номер, по избор + 4-цифрен
 * код на клон/поделение за 13-цифрен вариант) — официалният, публично документиран алгоритъм
 * на БУЛСТАТ регистъра. Ползва се при {@code registrationCountry = BG} (ekranRegistyr.xlsx,
 * поле "Identifier" под "Legal Person"/"Registration Country").
 */
public final class BgCompanyIdentifiers {

    private static final int[] W1 = {1, 2, 3, 4, 5, 6, 7, 8};
    private static final int[] W2 = {3, 4, 5, 6, 7, 8, 9, 10};
    private static final int[] W3 = {2, 7, 3, 5};
    private static final int[] W4 = {4, 9, 5, 7};
    // Precompiled — виж бележката в BgNationalIdentifiers за причината (код ревюто от 2026-09-05).
    private static final Pattern NINE_DIGITS = Pattern.compile("\\d{9}");
    private static final Pattern THIRTEEN_DIGITS = Pattern.compile("\\d{13}");

    private BgCompanyIdentifiers() {
    }

    /** {@code value} трябва да е точно 9 или 13 цифри; проверява контролната(ите) цифра(и). */
    public static boolean isValidBulstat(String value) {
        if (value == null
                || !(NINE_DIGITS.matcher(value).matches() || THIRTEEN_DIGITS.matcher(value).matches())) {
            return false;
        }
        int[] d = BgDigits.toIntArray(value);
        if (!checkNineDigitBase(d)) {
            return false;
        }
        return d.length == 9 || checkBranchSuffix(d);
    }

    private static boolean checkNineDigitBase(int[] d) {
        int control = weightedRemainder(d, 0, W1);
        if (control == 10) {
            control = weightedRemainder(d, 0, W2);
            if (control == 10) {
                control = 0;
            }
        }
        return control == d[8];
    }

    /**
     * Позиции 9,10,11,12 (1-индексирано; т.е. индекси 8-11 тук — деветата цифра е СЪЩАТА
     * като контролната цифра на 9-цифрената база, преизползва се като вход тук) тежат
     * съответно {@code W3}/{@code W4} и дават контролна цифра на позиция 13 (индекс 12).
     */
    private static boolean checkBranchSuffix(int[] d) {
        int control = weightedRemainder(d, 8, W3);
        if (control == 10) {
            control = weightedRemainder(d, 8, W4);
            if (control == 10) {
                control = 0;
            }
        }
        return control == d[12];
    }

    private static int weightedRemainder(int[] d, int offset, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += d[offset + i] * weights[i];
        }
        return sum % 11;
    }

}
