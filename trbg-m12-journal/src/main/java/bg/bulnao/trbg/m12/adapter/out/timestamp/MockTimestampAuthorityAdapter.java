package bg.bulnao.trbg.m12.adapter.out.timestamp;

import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Dev/тестова заглушка на доверителна услуга за квалифицирани времеви печати.
 * НЕ Е доказателствено валидна по eIDAS — само за локална разработка, докато не се
 * интегрира реален доставчик (виж чл. 12, ал. 5 НОИИСРЕАУ; Регламент (ЕС) № 910/2014).
 * Активна е само при {@code trbg.journal.timestamp-enabled=true}; иначе — {@link NoTimestampAdapter}.
 */
@Component
@ConditionalOnProperty(name = "trbg.journal.timestamp-enabled", havingValue = "true")
public class MockTimestampAuthorityAdapter implements TimestampAuthorityPort {

    private static final Logger log = LoggerFactory.getLogger(MockTimestampAuthorityAdapter.class);

    MockTimestampAuthorityAdapter() {
        log.error("Времевият печат на журнала е включен (TRBG_JOURNAL_TIMESTAMP_ENABLED=true), но е ПРОБЕН — "
                + "няма свързан реален доставчик и записите нямат доказателствен времеви печат.");
    }

    @Override
    public QualifiedTimestamp issueTimestamp() {
        return QualifiedTimestamp.mock(Instant.now());
    }
}
