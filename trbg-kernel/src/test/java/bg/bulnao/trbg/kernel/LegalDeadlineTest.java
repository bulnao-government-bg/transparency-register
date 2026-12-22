package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class LegalDeadlineTest {

    private static Instant at(String sofia) {
        return OffsetDateTime.parse(sofia).toInstant();
    }

    @Test
    void runs_until_the_end_of_the_last_day() {
        // понеделник + 7 = понеделник
        assertThat(LegalDeadline.endOf(at("2026-11-30T10:00:00+02:00"), 7)).isEqualTo(at("2026-12-07T23:59:59.999999+02:00"));
    }

    @Test
    void moves_from_saturday_or_sunday_to_the_end_of_monday() {
        Instant monday = at("2026-12-07T23:59:59.999999+02:00");
        assertThat(LegalDeadline.endOf(at("2026-12-02T10:00:00+02:00"), 3)).isEqualTo(monday); // събота
        assertThat(LegalDeadline.endOf(at("2026-12-03T10:00:00+02:00"), 3)).isEqualTo(monday); // неделя
        assertThat(LegalDeadline.endOf(LocalDate.of(2026, 12, 2), 3)).isEqualTo(monday);
    }

    @Test
    void counts_days_in_sofia_and_across_the_clock_change() {
        // 22:30 UTC на 30.11 вече е 01.12 в София
        assertThat(LegalDeadline.endOf(Instant.parse("2026-11-30T22:30:00Z"), 7)).isEqualTo(at("2026-12-08T23:59:59.999999+02:00"));
        assertThat(LegalDeadline.endOf(at("2026-10-22T10:00:00+03:00"), 7)).isEqualTo(at("2026-10-29T23:59:59.999999+02:00"));
    }
}
