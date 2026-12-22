package bg.bulnao.trbg.m09.adapter.out.regix;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BirthDatesTest {

    @Test
    void normalizes_known_forms() {
        assertThat(BirthDates.toIsoOrEmpty("1969-08-08")).isEqualTo("1969-08-08");
        assertThat(BirthDates.toIsoOrEmpty("1969-08-08T00:00:00.000")).isEqualTo("1969-08-08");
        assertThat(BirthDates.toIsoOrEmpty("08.08.1969")).isEqualTo("1969-08-08");
        assertThat(BirthDates.toIsoOrEmpty("750802")).isEqualTo("1975-08-02");
        assertThat(BirthDates.toIsoOrEmpty("050802")).isEqualTo("2005-08-02");
    }

    @Test
    void invalid_or_missing_is_empty() {
        assertThat(BirthDates.toIsoOrEmpty("990231")).isEmpty();
        assertThat(BirthDates.toIsoOrEmpty(null)).isEmpty();
        assertThat(BirthDates.toIsoOrEmpty("abc")).isEmpty();
    }
}
