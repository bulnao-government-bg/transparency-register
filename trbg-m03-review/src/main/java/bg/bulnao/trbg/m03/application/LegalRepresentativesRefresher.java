package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.port.out.RefreshLegalRepresentatives;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Равнение на една ЮЛ партида с ТР/БУЛСТАТ преди заявление за заличаване (М02) — същото
 * планиране като месечното равнение ({@link ReconciliationPlanner}), приложено веднага, без преглед
 * от администратор: представителите се актуализират, за да подпишат реалните законни представители.
 */
@Component
class LegalRepresentativesRefresher implements RefreshLegalRepresentatives {

    private final ReconciliationPlanner planner;
    private final FindRegistryRecord findRegistryRecord;
    private final ChangeParticulars changeParticulars;

    LegalRepresentativesRefresher(ReconciliationPlanner planner, FindRegistryRecord findRegistryRecord,
                                  ChangeParticulars changeParticulars) {
        this.planner = planner;
        this.findRegistryRecord = findRegistryRecord;
        this.changeParticulars = changeParticulars;
    }

    @Override
    public void refresh(RegistryIdentifier registryRecordId, Actor actor) {
        RegistryRecord record = findRegistryRecord.findById(registryRecordId)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + registryRecordId));
        // Само български ЮЛ са в ТР/БУЛСТАТ (както при вписването).
        if (!(record.particulars() instanceof LegalEntityParticulars legal)
                || !"BG".equalsIgnoreCase(legal.identity().registrationCountry())) {
            return;
        }
        // Недостъпен/ненамерен субект или прекратен статус не блокира заявлението — продължава с текущите
        // представители; достатъчността на подписите се преценява при подаването (SigningRequirement).
        ReconciliationItem item = planner.plan(UUID.randomUUID(), record, actor).orElse(null);
        if (item == null || item.deregistrationReason().isPresent()) {
            return;
        }
        if (item.proposedRegixRepresentatives().isPresent()) {
            // Справките в RegiX траят секунди, а се записва цялата партида — прочита се отново, за да не се
            // върнат стари данни върху промяна, направена междувременно.
            RegistryRecord fresh = findRegistryRecord.findById(registryRecordId).orElseThrow();
            changeParticulars.changeParticulars(fresh.id(),
                    ReconciliationService.withProposedRepresentatives((LegalEntityParticulars) fresh.particulars(),
                            item.proposedRegixRepresentatives().get()),
                    fresh.principal(), fresh.policyAreas(), fresh.areaOfInterest(), actor,
                    "Заявление за заличаване — актуализация на законните представители по ЕИК "
                            + legal.identity().identifier() + " от ТР/БУЛСТАТ.");
        }
    }
}
