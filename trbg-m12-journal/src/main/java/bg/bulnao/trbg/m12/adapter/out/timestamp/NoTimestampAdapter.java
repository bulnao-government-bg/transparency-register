package bg.bulnao.trbg.m12.adapter.out.timestamp;

import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Журнал без времеви печат ({@code trbg.journal.timestamp-enabled=false}, по подразбиране): часът е от сървъра,
 * а издателят в записа е {@code none}. Хеш-веригата и проверката на целостта работят както с печат.
 */
@Component
// Празен TRBG_JOURNAL_TIMESTAMP_ENABLED= в .env също значи изключено; грешно изписана стойност спира стартирането.
@ConditionalOnExpression("{'', 'false'}.contains('${trbg.journal.timestamp-enabled:false}'.trim().toLowerCase())")
public class NoTimestampAdapter implements TimestampAuthorityPort {

    @Override
    public QualifiedTimestamp issueTimestamp() {
        return QualifiedTimestamp.none(Instant.now());
    }
}
