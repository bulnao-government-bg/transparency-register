package bg.bulnao.trbg.m12.adapter.out.timestamp;

import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Dev/тестова заглушка на доверителна услуга за квалифицирани времеви печати.
 * НЕ Е доказателствено валидна по eIDAS — само за локална разработка, докато не се
 * интегрира реален доставчик (виж чл. 12, ал. 5 НОИИСРЕАУ; Регламент (ЕС) № 910/2014).
 * Активна е по подразбиране, освен когато е зададен друг Spring profile ("prod").
 */
@Component
@Profile("!prod")
public class MockTimestampAuthorityAdapter implements TimestampAuthorityPort {

    @Override
    public QualifiedTimestamp issueTimestamp() {
        return QualifiedTimestamp.mock(Instant.now());
    }
}
