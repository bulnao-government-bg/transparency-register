package bg.bulnao.trbg.m04.adapter.out.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MeetingNumberGeneratorAdapterTest {

    /** 31.12.2026 22:30 UTC вече е 1 януари 2027 г. в София — номерът носи „27“. */
    @Test
    void takes_the_year_in_sofia_not_in_utc() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject("SELECT nextval('meeting_number_seq')", Long.class)).thenReturn(1L);
        Clock newYearInSofia = Clock.fixed(Instant.parse("2026-12-31T22:30:00Z"), ZoneOffset.UTC);

        assertThat(new MeetingNumberGeneratorAdapter(jdbc, newYearInSofia).next().value()).startsWith("27-");
    }
}
