package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.out.ForeignerRegistryPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Dev/тестова заглушка на RegiX адаптера за Единния регистър на чужденците.
 * Активна при {@code trbg.regix.mode=mock} (по подразбиране). ЛНЧ, завършващ
 * на „-DECEASED", връща починало лице.
 */
@Component
@ConditionalOnProperty(name = "trbg.regix.mode", havingValue = "mock", matchIfMissing = true)
public class MockForeignerRegistryAdapter implements ForeignerRegistryPort {

    @Override
    public Optional<ForeignerRegistryRecord> lookup(String foreignerId, LookupContext context) {
        if (foreignerId == null || foreignerId.isBlank()) {
            return Optional.empty();
        }
        boolean deceased = foreignerId.endsWith("-DECEASED");
        return Optional.of(new ForeignerRegistryRecord(
                foreignerId,
                new PersonName("Тест", "Тестов", "Чужденец"),
                LocalDate.of(1980, 1, 1),
                deceased ? LocalDate.now() : null,
                "BGR",
                deceased ? RegistrySubjectStatus.DECEASED : RegistrySubjectStatus.ACTIVE,
                Instant.now()));
    }
}
