package bg.bulnao.trbg.m04.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeetingNumberTest {

    @Test
    void damm_matches_reference_example() {
        assertThat(MeetingNumber.damm("572")).isEqualTo(4);
    }

    @Test
    void format_produces_two_digit_year_sequence_and_check_digit() {
        MeetingNumber number = MeetingNumber.format(2026, 42);
        assertThat(number.value()).matches("26-000042\\d");
        assertThat(MeetingNumber.of(number.value())).isEqualTo(number);
    }

    @Test
    void of_rejects_wrong_check_digit() {
        String valid = MeetingNumber.format(2026, 42).value();
        char wrong = valid.charAt(9) == '0' ? '1' : '0';
        assertThatThrownBy(() -> MeetingNumber.of(valid.substring(0, 9) + wrong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("контролна цифра");
    }

    @Test
    void of_rejects_adjacent_digit_transposition() {
        String valid = MeetingNumber.format(2026, 12).value(); // 26-000012C
        String swapped = valid.substring(0, 7) + valid.charAt(8) + valid.charAt(7) + valid.charAt(9);
        assertThatThrownBy(() -> MeetingNumber.of(swapped)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void legacy_format_is_still_accepted() {
        assertThat(MeetingNumber.of("СР-2026-000142").value()).isEqualTo("СР-2026-000142");
    }

    @Test
    void format_accepts_full_range_and_rejects_overflow() {
        assertThat(MeetingNumber.format(2026, 999_999).value()).startsWith("26-999999");
        assertThatThrownBy(() -> MeetingNumber.format(2026, 1_000_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MeetingNumber.format(2026, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void of_rejects_garbage() {
        assertThatThrownBy(() -> MeetingNumber.of("x")).isInstanceOf(IllegalArgumentException.class);
    }
}
