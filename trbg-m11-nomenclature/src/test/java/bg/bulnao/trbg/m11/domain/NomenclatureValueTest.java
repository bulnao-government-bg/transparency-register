package bg.bulnao.trbg.m11.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class NomenclatureValueTest {

    @Test
    void active_without_validUntil_stays_active_after_start_date() {
        NomenclatureValue v = new NomenclatureValue(
                RegistryIdentifier.generate(), NomenclatureType.LEGAL_FORM, "OOD", "ООД",
                LocalDate.of(2026, 1, 1), null);

        assertThat(v.isActiveOn(LocalDate.of(2026, 1, 1))).isTrue();
        assertThat(v.isActiveOn(LocalDate.of(2030, 1, 1))).isTrue();
        assertThat(v.isActiveOn(LocalDate.of(2025, 12, 31))).isFalse();
    }

    @Test
    void inactive_after_validUntil() {
        NomenclatureValue v = new NomenclatureValue(
                RegistryIdentifier.generate(), NomenclatureType.COUNTRY, "BG", "България",
                LocalDate.of(2020, 1, 1), LocalDate.of(2026, 1, 1));

        assertThat(v.isActiveOn(LocalDate.of(2025, 12, 31))).isTrue();
        assertThat(v.isActiveOn(LocalDate.of(2026, 1, 1))).isFalse();
    }

    @Test
    void deactivated_returns_new_instance_with_validUntil_set_without_mutating_original() {
        NomenclatureValue v = new NomenclatureValue(
                RegistryIdentifier.generate(), NomenclatureType.LEGAL_FORM, "AD", "Акционерно дружество",
                LocalDate.of(2026, 1, 1), null);

        NomenclatureValue deactivated = v.deactivated(LocalDate.of(2026, 6, 1));

        assertThat(v.validUntil()).isEmpty();
        assertThat(deactivated.validUntil()).contains(LocalDate.of(2026, 6, 1));
        assertThat(deactivated.id()).isEqualTo(v.id());
        assertThat(deactivated.code()).isEqualTo(v.code());
        assertThat(deactivated.isActiveOn(LocalDate.of(2026, 5, 1))).isTrue();
        assertThat(deactivated.isActiveOn(LocalDate.of(2026, 6, 1))).isFalse();
    }
}

