package bg.bulnao.trbg.m09.adapter.out.persistence;

import bg.bulnao.trbg.m09.domain.RegixCallLogEntry;
import bg.bulnao.trbg.m09.port.out.RegixCallLogPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;

/**
 * Insert-only технически лог — обикновена таблица (не hash-верижна, за
 * разлика от М12), затова {@link JdbcTemplate}, не JPA entity/repository.
 * Грешка при запис никога не бива да съборя реалната RegiX справка — логва се
 * локално и се преглъща (виж единствения извикващ, {@code RegixClient}). Записът
 * е извън транзакцията на извикващия: остава и при отказано подаване.
 */
@Component
class JdbcRegixCallLogAdapter implements RegixCallLogPort {

    private static final Logger log = LoggerFactory.getLogger(JdbcRegixCallLogAdapter.class);

    private final JdbcTemplate jdbc;

    JdbcRegixCallLogAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void record(RegixCallLogEntry entry) {
        try {
            jdbc.update("""
                    INSERT INTO regix_call_log
                        (operation, started_at, duration_ms, http_status, outcome, error_message,
                         service_uri, masked_identifier, raw_request, raw_response)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    entry.operation(), Timestamp.from(entry.startedAt()), entry.durationMs(), entry.httpStatus(),
                    entry.outcome(), entry.errorMessage(), entry.serviceUri(), entry.maskedIdentifier(),
                    entry.rawRequest(), entry.rawResponse());
        } catch (RuntimeException e) {
            log.warn("Неуспешен запис в regix_call_log: {}", e.toString());
        }
    }
}
