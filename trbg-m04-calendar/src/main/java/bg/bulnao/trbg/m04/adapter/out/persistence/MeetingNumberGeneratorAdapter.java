package bg.bulnao.trbg.m04.adapter.out.persistence;

import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.out.MeetingNumberGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Year;
import java.time.ZoneId;

/**
 * Генерира регистрационния номер на среща чрез PostgreSQL SEQUENCE
 * (meeting_number_seq, виж V5__m04_calendar_core.sql) — аналогично на
 * RegistrationNumberGeneratorAdapter в М01.
 */
@Component
class MeetingNumberGeneratorAdapter implements MeetingNumberGenerator {

    // изрично София — контейнерите вървят в UTC, а номерът не се променя след издаване (както в М01)
    private static final ZoneId SOFIA_ZONE = ZoneId.of("Europe/Sofia");

    private final JdbcTemplate jdbcTemplate;

    private final Clock clock;

    @Autowired
    MeetingNumberGeneratorAdapter(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, Clock.systemUTC());
    }

    MeetingNumberGeneratorAdapter(JdbcTemplate jdbcTemplate, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    @Override
    public MeetingNumber next() {
        Long sequence = jdbcTemplate.queryForObject("SELECT nextval('meeting_number_seq')", Long.class);
        return MeetingNumber.format(Year.now(clock.withZone(SOFIA_ZONE)).getValue(), sequence);
    }
}
