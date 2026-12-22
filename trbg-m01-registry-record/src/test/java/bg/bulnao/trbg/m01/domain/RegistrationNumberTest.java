package bg.bulnao.trbg.m01.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Проверява методиката от Приложение № 3 към чл. 11, ал. 5 от НОИИСРЕАУ за генериране
 * на уникален регистров идентификатор (УРИ), включително точния пример от приложението.
 */
class RegistrationNumberTest {

    @Test
    void generate_matches_the_worked_example_from_appendix_3() {
        // Пример от Приложение № 3: основа "247500115002459" (година=24, ЕБК="7500",
        // ден=115, пореден номер=002459) → контролна цифра = (247+500+115+002+459) mod 10
        // = 1323 mod 10 = 3 → краен УРИ "2475001150024593".
        RegistrationNumber number = RegistrationNumber.generate(2024, "7500", 115, 2459);

        assertThat(number.value()).isEqualTo("2475001150024593");
    }

    @Test
    void generate_produces_16_digits() {
        RegistrationNumber number = RegistrationNumber.generate(2026, "0500", 1, 1);

        assertThat(number.value()).hasSize(16);
        assertThat(number.value()).matches("^\\d{16}$");
    }

    @Test
    void of_accepts_a_previously_generated_value() {
        RegistrationNumber number = RegistrationNumber.of("2475001150024593");

        assertThat(number.value()).isEqualTo("2475001150024593");
    }

    @Test
    void of_rejects_the_old_placeholder_format() {
        assertThatThrownBy(() -> RegistrationNumber.of("РИ-2026-000001"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void of_rejects_wrong_length() {
        assertThatThrownBy(() -> RegistrationNumber.of("123"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generate_rejects_ebk_code_not_exactly_4_digits() {
        assertThatThrownBy(() -> RegistrationNumber.generate(2026, "050", 1, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generate_rejects_day_of_year_out_of_range() {
        assertThatThrownBy(() -> RegistrationNumber.generate(2026, "0500", 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RegistrationNumber.generate(2026, "0500", 367, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generate_wraps_sequence_beyond_six_digits() {
        RegistrationNumber wrapped = RegistrationNumber.generate(2026, "0500", 1, 1_000_001);
        RegistrationNumber unwrapped = RegistrationNumber.generate(2026, "0500", 1, 1);

        assertThat(wrapped.value()).isEqualTo(unwrapped.value());
    }
}
