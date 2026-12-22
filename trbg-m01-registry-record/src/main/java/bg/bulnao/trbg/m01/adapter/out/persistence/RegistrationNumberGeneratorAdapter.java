package bg.bulnao.trbg.m01.adapter.out.persistence;

import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.port.out.RegistrationNumberGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Генерира регистровия идентификатор (УРИ) по методиката от Приложение № 3 към НОИИСРЕАУ
 * (виж {@link RegistrationNumber#generate}). Поредният номер идва от PostgreSQL SEQUENCE
 * (registration_number_seq, виж V3__m01_registry_record_core.sql) — гарантира уникалност и
 * монотонност дори при паралелни заявки, без нужда от заключване на ниво приложение. Датата
 * (година + пореден ден в годината) се взима от системния часовник в момента на вписване,
 * изрично в Europe/Sofia (не JVM default zone — контейнерите обичайно вървят в UTC, а
 * регистровият номер е непроменим след издаване, виж код ревюто от 2026-09-05).
 */
@Component
class RegistrationNumberGeneratorAdapter implements RegistrationNumberGenerator {

    private static final ZoneId SOFIA_ZONE = ZoneId.of("Europe/Sofia");

    private final JdbcTemplate jdbcTemplate;
    private final String ebkCode;

    RegistrationNumberGeneratorAdapter(JdbcTemplate jdbcTemplate,
                                        @Value("${trbg.registry.ebk-code:0500}") String ebkCode) {
        this.jdbcTemplate = jdbcTemplate;
        this.ebkCode = ebkCode;
    }

    @Override
    public RegistrationNumber next() {
        Long sequence = jdbcTemplate.queryForObject("SELECT nextval('registration_number_seq')", Long.class);
        LocalDate today = LocalDate.now(SOFIA_ZONE);
        return RegistrationNumber.generate(today.getYear(), ebkCode, today.getDayOfYear(), sequence);
    }
}
