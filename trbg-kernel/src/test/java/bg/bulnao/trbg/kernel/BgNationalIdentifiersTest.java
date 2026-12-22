package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BgNationalIdentifiersTest {

    // Тестови вектори, пресметнати по официалния тегловен алгоритъм (тегла 2,4,8,5,10,9,7,3,6,
    // остатък по модул 11) за дата на раждане 17.05.1990 + произволен пореден номер 123 —
    // НЕ реален издаден ЕГН, само математически валиден за целите на теста.
    private static final String VALID_EGN = "9005171234";
    private static final String INVALID_CHECKSUM_EGN = "9005171235";
    // 17.05.1890 (месец с офсет +20 за родени преди 1900 г.) + пореден номер 123, checksum-валиден.
    private static final String VALID_EGN_PRE_1900 = "9025171239";
    // 17.05.2005 (месец с офсет +40 за родени след 2000 г.) + пореден номер 123, checksum-валиден.
    private static final String VALID_EGN_POST_2000 = "0545171235";
    // 30 февруари 1990 г. (не съществува) — checksum-валиден, но датата е невъзможна.
    private static final String EGN_CHECKSUM_OK_IMPOSSIBLE_DATE = "9002301231";
    // Месец "13" — невъзможен за ЕГН на всеки век, но checksum-валиден по ЛНЧ алгоритъма (21,19,17,13,11,9,7,3,1).
    private static final String VALID_LNCH = "9013171235";

    @Test
    void canonical_type_id_accepts_only_the_three_types_and_their_registry_spellings() {
        assertThat(BgNationalIdentifiers.canonicalTypeId("egn")).isEqualTo("EGN");
        assertThat(BgNationalIdentifiers.canonicalTypeId("LNCh")).isEqualTo("LNZ");
        assertThat(BgNationalIdentifiers.canonicalTypeId("lnz")).isEqualTo("LNZ");
        assertThat(BgNationalIdentifiers.canonicalTypeId("Other")).isEqualTo("OTHER");
        assertThat(BgNationalIdentifiers.canonicalTypeId("XYZ")).isNull();
        assertThat(BgNationalIdentifiers.canonicalTypeId(" EGN")).isNull();
        assertThat(BgNationalIdentifiers.canonicalTypeId(null)).isNull();
    }

    @Test
    void valid_egn_passes_checksum() {
        assertThat(BgNationalIdentifiers.isValidEgn(VALID_EGN)).isTrue();
    }

    @Test
    void egn_with_wrong_checksum_digit_fails() {
        assertThat(BgNationalIdentifiers.isValidEgn(INVALID_CHECKSUM_EGN)).isFalse();
    }

    @Test
    void egn_with_impossible_month_fails() {
        // месец "13" (индекси 2-3) не съществува нито в 19хх, нито с +20/+40 офсет
        assertThat(BgNationalIdentifiers.isValidEgn("9013171234")).isFalse();
    }

    @Test
    void egn_must_be_exactly_ten_digits() {
        assertThat(BgNationalIdentifiers.isValidEgn("900517123")).isFalse();
        assertThat(BgNationalIdentifiers.isValidEgn("90051712345")).isFalse();
        assertThat(BgNationalIdentifiers.isValidEgn(null)).isFalse();
    }

    @Test
    void egn_with_non_digit_characters_fails() {
        assertThat(BgNationalIdentifiers.isValidEgn("900517123A")).isFalse();
    }

    @Test
    void egn_accepts_month_offset_plus_20_for_people_born_before_1900() {
        assertThat(BgNationalIdentifiers.isValidEgn(VALID_EGN_PRE_1900)).isTrue();
    }

    @Test
    void egn_accepts_month_offset_plus_40_for_people_born_after_2000() {
        assertThat(BgNationalIdentifiers.isValidEgn(VALID_EGN_POST_2000)).isTrue();
    }

    @Test
    void egn_rejects_checksum_valid_but_calendar_impossible_date() {
        // 30 февруари не съществува — денят е в диапазон 1-31, но не е реална дата.
        assertThat(BgNationalIdentifiers.isValidEgn(EGN_CHECKSUM_OK_IMPOSSIBLE_DATE)).isFalse();
    }

    @Test
    void lnch_checksum_validates_official_weighted_algorithm() {
        assertThat(BgNationalIdentifiers.isValidLnchChecksum(VALID_LNCH)).isTrue();
        assertThat(BgNationalIdentifiers.isValidLnchChecksum("1234567890")).isFalse();
    }

    @Test
    void lnch_checksum_must_be_exactly_ten_digits() {
        assertThat(BgNationalIdentifiers.isValidLnchChecksum("123")).isFalse();
        assertThat(BgNationalIdentifiers.isValidLnchChecksum(null)).isFalse();
    }

    @Test
    void validate_classifies_egn_lnch_and_invalid_in_that_order() {
        assertThat(BgNationalIdentifiers.validate(VALID_EGN))
                .isEqualTo(new BgNationalIdentifiers.PersonalIdentifierValidation(
                        true, BgNationalIdentifiers.PersonalIdentifierType.EGN));
        assertThat(BgNationalIdentifiers.validate(VALID_LNCH))
                .isEqualTo(new BgNationalIdentifiers.PersonalIdentifierValidation(
                        true, BgNationalIdentifiers.PersonalIdentifierType.LNCH));
        assertThat(BgNationalIdentifiers.validate("1234567890"))
                .isEqualTo(new BgNationalIdentifiers.PersonalIdentifierValidation(
                        false, BgNationalIdentifiers.PersonalIdentifierType.INVALID));
        assertThat(BgNationalIdentifiers.validate(EGN_CHECKSUM_OK_IMPOSSIBLE_DATE).valid()).isFalse();
        assertThat(BgNationalIdentifiers.validate("123").valid()).isFalse();
        assertThat(BgNationalIdentifiers.validate(null).valid()).isFalse();
    }

    @Test
    void lnch_accepts_any_ten_digits_without_checksum() {
        // Съзнателно НЕ checksum — виж javadoc на isValidLnchFormat.
        assertThat(BgNationalIdentifiers.isValidLnchFormat(INVALID_CHECKSUM_EGN)).isTrue();
        assertThat(BgNationalIdentifiers.isValidLnchFormat("0000000000")).isTrue();
    }

    @Test
    void lnch_still_requires_exactly_ten_digits() {
        assertThat(BgNationalIdentifiers.isValidLnchFormat("123")).isFalse();
        assertThat(BgNationalIdentifiers.isValidLnchFormat(null)).isFalse();
    }

    @Test
    void date_of_birth_accepts_valid_iso_date() {
        assertThat(BgNationalIdentifiers.isValidIsoDate("1990-05-17")).isTrue();
    }

    @Test
    void date_of_birth_rejects_malformed_or_impossible_date() {
        assertThat(BgNationalIdentifiers.isValidIsoDate("17-05-1990")).isFalse();
        assertThat(BgNationalIdentifiers.isValidIsoDate("1990-02-30")).isFalse();
        assertThat(BgNationalIdentifiers.isValidIsoDate(null)).isFalse();
    }

    @Test
    void typeIdCodeOf_returns_EGN_for_checksum_valid_egn() {
        assertThat(BgNationalIdentifiers.typeIdCodeOf(VALID_EGN)).isEqualTo("EGN");
    }

    @Test
    void typeIdCodeOf_returns_LNZ_for_ten_digits_that_fail_egn_checksum() {
        // известен практически проблем — реално издадени ЛНЧ номера не винаги минават
        // checksum (виж isValidLnchFormat javadoc) — typeIdCodeOf затова НЕ изисква ЛНЧ
        // checksum, само формат (10 цифри и не е валиден ЕГН).
        assertThat(BgNationalIdentifiers.typeIdCodeOf(INVALID_CHECKSUM_EGN)).isEqualTo("LNZ");
        assertThat(BgNationalIdentifiers.typeIdCodeOf("1234567890")).isEqualTo("LNZ");
    }

    @Test
    void typeIdCodeOf_returns_null_for_non_ten_digit_values() {
        assertThat(BgNationalIdentifiers.typeIdCodeOf("123")).isNull();
        assertThat(BgNationalIdentifiers.typeIdCodeOf(null)).isNull();
        assertThat(BgNationalIdentifiers.typeIdCodeOf("1990-05-17")).isNull(); // TYPEID=OTHER (дата) — не са 10 цифри
    }
}
