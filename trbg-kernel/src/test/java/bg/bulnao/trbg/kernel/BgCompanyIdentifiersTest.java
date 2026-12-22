package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Тестовите вектори са пресметнати по алгоритъма, публично документиран в
 * (напр.) bsv-bg.com "Контролни цифри ползвани в България" — не са ЕИК на реални дружества.
 */
class BgCompanyIdentifiersTest {

    private static final String VALID_EIK9 = "123456786";
    private static final String INVALID_EIK9 = "123456787";
    private static final String VALID_EIK13 = "1234567860016";
    private static final String INVALID_EIK13_BAD_BRANCH = "1234567860017";

    @Test
    void valid_nine_digit_eik_passes() {
        assertThat(BgCompanyIdentifiers.isValidBulstat(VALID_EIK9)).isTrue();
    }

    @Test
    void nine_digit_eik_with_wrong_checksum_fails() {
        assertThat(BgCompanyIdentifiers.isValidBulstat(INVALID_EIK9)).isFalse();
    }

    @Test
    void valid_thirteen_digit_eik_branch_passes() {
        assertThat(BgCompanyIdentifiers.isValidBulstat(VALID_EIK13)).isTrue();
    }

    @Test
    void thirteen_digit_eik_with_wrong_branch_checksum_fails() {
        assertThat(BgCompanyIdentifiers.isValidBulstat(INVALID_EIK13_BAD_BRANCH)).isFalse();
    }

    @Test
    void thirteen_digit_eik_with_broken_nine_digit_base_fails_even_if_branch_digit_matches() {
        // Първите 9 цифри сами по себе си трябва да минат checksum-а, преди изобщо да се
        // проверява 13-тата (клон) цифра.
        String brokenBase = INVALID_EIK9 + "0016";
        assertThat(BgCompanyIdentifiers.isValidBulstat(brokenBase)).isFalse();
    }

    @Test
    void wrong_length_is_rejected() {
        assertThat(BgCompanyIdentifiers.isValidBulstat("12345678")).isFalse(); // 8 цифри
        assertThat(BgCompanyIdentifiers.isValidBulstat("1234567890")).isFalse(); // 10 цифри
        assertThat(BgCompanyIdentifiers.isValidBulstat(null)).isFalse();
    }

    @Test
    void non_digit_characters_are_rejected() {
        assertThat(BgCompanyIdentifiers.isValidBulstat("12345678A")).isFalse();
    }
}
