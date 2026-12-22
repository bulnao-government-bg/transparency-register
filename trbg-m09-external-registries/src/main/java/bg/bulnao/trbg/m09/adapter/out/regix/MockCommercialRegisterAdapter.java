package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.out.CommercialRegisterPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Dev/тестова заглушка на RegiX адаптера за Търговския регистър/РЮЛНЦ (+БУЛСТАТ
 * fallback). Активна при {@code trbg.regix.mode=mock} (по подразбиране). По
 * подразбиране връща действащо ЮЛ с един измислен представляващ
 * („0000000000"); код, завършващ на „-TERMINATED", връща прекратено ЮЛ.
 */
@Component
@ConditionalOnProperty(name = "trbg.regix.mode", havingValue = "mock", matchIfMissing = true)
public class MockCommercialRegisterAdapter implements CommercialRegisterPort {

    private static final String DEV_REPRESENTATIVE_NATIONAL_ID = "0000000000";

    @Override
    public Optional<CommercialRegisterEntry> lookup(String registrationCode, LookupContext context) {
        if (registrationCode == null || registrationCode.isBlank()) {
            return Optional.empty();
        }
        boolean terminated = registrationCode.endsWith("-TERMINATED");
        List<Manager> managers = terminated ? List.of() : List.of(new Manager(
                DEV_REPRESENTATIVE_NATIONAL_ID, "EGN", new PersonName("Тест", "Тестов", "Управител"), "Представители"));
        return Optional.of(new CommercialRegisterEntry(
                registrationCode, "ДЕВ МОК ООД", "ООД", "Дружество с ограничена отговорност",
                "Управлява се от управител", "Заедно и поотделно",
                terminated ? RegistrySubjectStatus.TERMINATED : RegistrySubjectStatus.ACTIVE,
                RegistrySource.COMMERCIAL_REGISTER, managers));
    }
}
