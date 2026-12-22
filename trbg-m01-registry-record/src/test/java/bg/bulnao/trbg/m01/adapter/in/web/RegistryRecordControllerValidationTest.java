package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.DraftActRequest;
import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.EntityIdentityRequest;
import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.PersonRequest;
import bg.bulnao.trbg.m01.adapter.in.web.RegistryRecordController.RepresentativeRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверява, че class-level constraint-ите (ValidNationalId/ValidBulstat/ValidActIdentifier),
 * добавени по ekranRegistyr.xlsx + допълнителните искания на потребителя (ЕГН/ЕИК checksum,
 * формат на act identifier), реално се задействат от jakarta.validation, не само компилират.
 */
class RegistryRecordControllerValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void valid_egn_person_has_no_violations() {
        PersonRequest person = new PersonRequest("EGN", "9005171234", "Иван", null, "Иванов");
        assertThat(validator.validate(person)).isEmpty();
    }

    @Test
    void person_with_bad_egn_checksum_is_rejected() {
        PersonRequest person = new PersonRequest("EGN", "9005171235", "Иван", null, "Иванов");
        Set<ConstraintViolation<PersonRequest>> violations = validator.validate(person);
        assertThat(violations).isNotEmpty();
    }

    @Test
    void unknown_identifier_type_is_rejected() {
        assertThat(validator.validate(new PersonRequest("XYZ", "9005171235", "Иван", null, "Иванов"))).isNotEmpty();
        assertThat(validator.validate(
                new RepresentativeRequest("XYZ", "9005171235", "Иван", null, "Иванов", null))).isNotEmpty();
    }

    @Test
    void identifier_type_spelled_differently_is_checked_and_stored_canonically() {
        assertThat(validator.validate(new PersonRequest("egn", "9005171235", "Иван", null, "Иванов"))).isNotEmpty();

        RepresentativeRequest lnch = new RepresentativeRequest("LNCh", "9005171235", "Иван", null, "Иванов", null);
        assertThat(validator.validate(lnch)).isEmpty();
        assertThat(lnch.toDomain().identifierType()).isEqualTo("LNZ");
        assertThat(new PersonRequest("egn", "9005171234", "Иван", null, "Иванов").toDomain().identifierType())
                .isEqualTo("EGN");
    }

    @Test
    void representative_with_egn_type_still_gets_checksum_checked() {
        // reprIdentifier има само max=255 (не min=10) на DTO ниво, но checksum-ът важи
        // винаги когато избраният вид е реално EGN.
        RepresentativeRequest rep = new RepresentativeRequest("EGN", "9005171235", "Иван", null, "Иванов", null);
        assertThat(validator.validate(rep)).isNotEmpty();
    }

    @Test
    void representative_date_of_birth_identifier_passes_with_valid_iso_date() {
        RepresentativeRequest rep = new RepresentativeRequest("OTHER", "1990-05-17", "Джон", null, "Смит", null);
        assertThat(validator.validate(rep)).isEmpty();
    }

    @Test
    void representative_date_of_birth_identifier_fails_with_malformed_date() {
        RepresentativeRequest rep = new RepresentativeRequest("OTHER", "17-05-1990", "Джон", null, "Смит", null);
        assertThat(validator.validate(rep)).isNotEmpty();
    }

    @Test
    void bg_entity_with_valid_bulstat_has_no_violations() {
        EntityIdentityRequest identity = new EntityIdentityRequest("BG", "Агенция по вписванията", "123456786", "Тест ЕООД");
        assertThat(validator.validate(identity)).isEmpty();
    }

    @Test
    void bg_entity_with_invalid_bulstat_checksum_is_rejected() {
        EntityIdentityRequest identity = new EntityIdentityRequest("BG", "Агенция по вписванията", "123456787", "Тест ЕООД");
        assertThat(validator.validate(identity)).isNotEmpty();
    }

    @Test
    void foreign_entity_identifier_is_not_checked_as_bulstat() {
        // Различна от BG държава -> identifier е код/номер на дело по местния регистър,
        // формат различен от БУЛСТАТ checksum-а -> НЕ важи тук.
        EntityIdentityRequest identity = new EntityIdentityRequest("DE", "Amtsgericht", "HRB123456", "Test GmbH");
        assertThat(validator.validate(identity)).isEmpty();
    }

    @Test
    void parliament_signature_format_is_validated() {
        DraftActRequest valid = new DraftActRequest("SIGNNA", "51-554-01-179", null, "Описание");
        DraftActRequest invalid = new DraftActRequest("SIGNNA", "not-a-signature", null, "Описание");
        assertThat(validator.validate(valid)).isEmpty();
        assertThat(validator.validate(invalid)).isNotEmpty();
    }

    @Test
    void public_consultation_number_format_is_validated() {
        DraftActRequest valid = new DraftActRequest("NUMOK", "12582-K", null, "Описание");
        DraftActRequest invalid = new DraftActRequest("NUMOK", "12582", null, "Описание");
        assertThat(validator.validate(valid)).isEmpty();
        assertThat(validator.validate(invalid)).isNotEmpty();
    }

    @Test
    void act_identifier_is_optional_and_skipped_when_blank() {
        DraftActRequest noId = new DraftActRequest("SIGNNA", null, null, "Описание");
        assertThat(validator.validate(noId)).isEmpty();
    }
}
