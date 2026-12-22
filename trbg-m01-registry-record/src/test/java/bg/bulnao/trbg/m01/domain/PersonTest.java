package bg.bulnao.trbg.m01.domain;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PersonTest {

    @Test
    void is_manually_entered_by_default_when_source_absent() {
        Person p = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов", Optional.empty());

        assertThat(p.isManuallyEntered()).isTrue();
    }

    @Test
    void is_manually_entered_for_manual_source() {
        Person p = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов", Optional.of("MANUAL"));

        assertThat(p.isManuallyEntered()).isTrue();
    }

    @Test
    void is_not_manually_entered_only_for_regix_source() {
        Person p = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов", Optional.of("regix"));

        assertThat(p.isManuallyEntered()).isFalse();
    }

    @Test
    void unrecognized_or_blank_source_falls_back_to_manually_entered() {
        Person garbage = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов", Optional.of("x"));
        Person blank = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов", Optional.of(""));

        assertThat(garbage.isManuallyEntered()).isTrue();
        assertThat(blank.isManuallyEntered()).isTrue();
    }
}
