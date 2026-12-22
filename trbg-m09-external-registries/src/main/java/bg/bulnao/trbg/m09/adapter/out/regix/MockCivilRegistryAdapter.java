package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.out.CivilRegistryPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Dev/тестова заглушка на RegiX адаптера за ЕСГРАОН. Активна при
 * {@code trbg.regix.mode=mock} (по подразбиране). Всяко ЕГН/ЛНЧ е „живо" с
 * фиктивни имена; идентификатор, завършващ на „-DECEASED", връща починало
 * лице — за ръчно тестване на служебното заличаване в М03 (чл. 8, ал. 2).
 */
@Component
@ConditionalOnProperty(name = "trbg.regix.mode", havingValue = "mock", matchIfMissing = true)
public class MockCivilRegistryAdapter implements CivilRegistryPort {

    @Override
    public Optional<CivilRegistryRecord> lookup(String nationalId, LookupContext context) {
        if (nationalId == null || nationalId.isBlank()) {
            return Optional.empty();
        }
        boolean deceased = nationalId.endsWith("-DECEASED");
        return Optional.of(new CivilRegistryRecord(
                nationalId,
                new PersonName("Тест", "Тестов", "Тестов"),
                LocalDate.of(1980, 1, 1),
                deceased ? LocalDate.now() : null,
                deceased ? RegistrySubjectStatus.DECEASED : RegistrySubjectStatus.ACTIVE,
                Instant.now()));
    }
}
