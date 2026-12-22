package bg.bulnao.trbg.m09.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.event.ExternalRegistryQueried;
import bg.bulnao.trbg.m09.port.in.CheckRegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m09.port.in.VerifyLegalRepresentation;
import bg.bulnao.trbg.m09.port.out.CivilRegistryPort;
import bg.bulnao.trbg.m09.port.out.CommercialRegisterPort;
import bg.bulnao.trbg.m09.port.out.ForeignerRegistryPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Оркестрира насрещните проверки към първичните регистри. Всяка справка се
 * журнализира през М12 (чл. 12, ал. 2 ЗППИ), независимо от изхода. Адаптерите
 * никога не хвърлят — при недостъпност връщат {@link Optional#empty()}
 * (деградиран режим); тогава статусът е {@link RegistrySubjectStatus#UNAVAILABLE}
 * и НЕ води до служебно действие / блокиране на подаване.
 */
@Service
public class ExternalRegistryService
        implements VerifyLegalRepresentation, CheckRegistrySubjectStatus, LookupRegistrySubject {

    private static final Logger log = LoggerFactory.getLogger(ExternalRegistryService.class);

    /** Синтетичен агрегат за журнала при autofill справки, направени преди да има партида. */
    private static final RegistryIdentifier PRE_REGISTRATION_AGGREGATE =
            RegistryIdentifier.of("00000000-0000-0000-0000-000000000009");

    private static final Set<RegistrySubjectStatus> TERMINAL = EnumSet.of(RegistrySubjectStatus.DECEASED,
            RegistrySubjectStatus.INCAPACITATED, RegistrySubjectStatus.TERMINATED, RegistrySubjectStatus.DELETED);

    private final CommercialRegisterPort commercialRegisterPort;
    private final CivilRegistryPort civilRegistryPort;
    private final ForeignerRegistryPort foreignerRegistryPort;
    private final AppendJournalEntry journal;
    /** Общ прекъсвач за ГРАО/чужденец справките — М01/М02 autofill+блокировка И М03 равнението
     * (служебното заличаване на починали спира, докато е изключен). ЮЛ проверките (ТР/БУЛСТАТ)
     * не се управляват от този флаг. */
    private final boolean naturalPersonLookupEnabled;
    /** ponytail: trbg.regix.skip-tr е диагностичен байпас на ТР (виж RegixCommercialRegisterAdapter) —
     * докато е включен, lookup() може да мине само през БУЛСТАТ, който никога не връща терминален
     * статус. За checkEntityAlive (submit-time блокировка) това би означавало тих, недокументиран
     * провал на проверката — затова тук третираме skip-tr като „не мога да потвърдя" (UNAVAILABLE,
     * блокира + алармира админ), вместо мълчаливо да пуснем подаването. */
    private final boolean skipTr;

    private final TransactionTemplate afterRollback;

    public ExternalRegistryService(CommercialRegisterPort commercialRegisterPort,
                                    CivilRegistryPort civilRegistryPort,
                                    ForeignerRegistryPort foreignerRegistryPort,
                                    AppendJournalEntry journal,
                                    PlatformTransactionManager transactionManager,
                                    @Value("${trbg.regix.natural-person-lookup-enabled:true}") boolean naturalPersonLookupEnabled,
                                    @Value("${trbg.regix.skip-tr:false}") boolean skipTr) {
        this.commercialRegisterPort = commercialRegisterPort;
        this.civilRegistryPort = civilRegistryPort;
        this.foreignerRegistryPort = foreignerRegistryPort;
        this.journal = journal;
        this.afterRollback = new TransactionTemplate(transactionManager);
        this.afterRollback.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.naturalPersonLookupEnabled = naturalPersonLookupEnabled;
        this.skipTr = skipTr;
    }

    // --- VerifyLegalRepresentation / CheckRegistrySubjectStatus (М03 равнение) -----------------

    @Override
    public Outcome verify(RegistryIdentifier registryRecordId, String registrationCode,
                           String representativeNationalId, Actor actor) {
        LookupContext ctx = LookupContext.registration(registryRecordId,
                registryRecordId == null ? "n/a" : registryRecordId.asUuid().toString(), null);
        Optional<CommercialRegisterEntry> entry = safe(() -> commercialRegisterPort.lookup(registrationCode, ctx));
        Outcome outcome = entry.isEmpty() ? Outcome.UNAVAILABLE
                : entry.get().isRepresentative(representativeNationalId) ? Outcome.CONFIRMED : Outcome.NOT_CONFIRMED;
        recordQuery(registryRecordId, RegistrySource.COMMERCIAL_REGISTER, registrationCode, outcome.name(), actor);
        return outcome;
    }

    @Override
    public RegistrySubjectStatus checkNaturalPerson(RegistryIdentifier registryRecordId, String nationalId,
                                                    String identifierType, Actor actor) {
        if (!naturalPersonLookupEnabled || !BgNationalIdentifiers.isRegixVerifiableType(identifierType)) {
            return RegistrySubjectStatus.UNAVAILABLE; // изключено -> равнението изчаква, не заличава
        }
        LookupContext ctx = LookupContext.reconciliation(registryRecordId);
        boolean foreigner = !"EGN".equalsIgnoreCase(identifierType);
        RegistrySource source = foreigner ? RegistrySource.FOREIGNER_REGISTRY : RegistrySource.CIVIL_REGISTRY;
        RegistrySubjectStatus status = (foreigner
                ? safe(() -> foreignerRegistryPort.lookup(nationalId, ctx)).map(ForeignerRegistryRecord::status)
                : safe(() -> civilRegistryPort.lookup(nationalId, ctx)).map(CivilRegistryRecord::status))
                .orElse(RegistrySubjectStatus.UNAVAILABLE);
        recordQuery(registryRecordId, source, nationalId, status.name(), actor);
        return status;
    }

    @Override
    public LegalEntityStatus checkLegalEntity(RegistryIdentifier registryRecordId, String registrationCode, Actor actor) {
        LookupContext ctx = LookupContext.reconciliation(registryRecordId);
        Optional<CommercialRegisterEntry> entry = safe(() -> commercialRegisterPort.lookup(registrationCode, ctx));
        RegistrySubjectStatus status = entry.map(CommercialRegisterEntry::status).orElse(RegistrySubjectStatus.UNAVAILABLE);
        recordQuery(registryRecordId, RegistrySource.COMMERCIAL_REGISTER, registrationCode, status.name(), actor);
        return new LegalEntityStatus(status, entry.isPresent(), entry.map(CommercialRegisterEntry::managers).orElse(List.of()));
    }

    // --- LookupRegistrySubject (М01/М02 autofill + блокировка) ---------------------------------

    @Override
    public Optional<NaturalPerson> lookupNaturalPerson(String identifier, String identifierType,
                                                        LookupContext context, Actor actor) {
        if (!naturalPersonLookupEnabled) {
            return Optional.empty();
        }
        if (!BgNationalIdentifiers.isRegixVerifiableType(identifierType)) {
            // трети тип идентификатор (дата на раждане за чужденец без ЕГН/ЛНЧ) — няма справка в RegiX
            return Optional.empty();
        }
        boolean foreigner = !"EGN".equalsIgnoreCase(identifierType);
        RegistrySource source = foreigner ? RegistrySource.FOREIGNER_REGISTRY : RegistrySource.CIVIL_REGISTRY;

        Optional<NaturalPerson> view;
        if (foreigner) {
            view = safe(() -> foreignerRegistryPort.lookup(identifier, context)).map(r ->
                    new NaturalPerson(r.name(), r.birthDate(), TERMINAL.contains(r.status())));
        } else {
            view = safe(() -> civilRegistryPort.lookup(identifier, context)).map(r ->
                    new NaturalPerson(r.name(), r.birthDate(), TERMINAL.contains(r.status())));
        }
        recordQuery(context.registryRecordId(), source, identifier,
                view.map(v -> v.terminal() ? "TERMINAL" : "FOUND").orElse("UNAVAILABLE"), actor);
        return view;
    }

    @Override
    public Optional<LegalEntity> lookupLegalEntity(String registrationCode, LookupContext context, Actor actor) {
        Optional<CommercialRegisterEntry> entry = safe(() -> commercialRegisterPort.lookup(registrationCode, context));
        Optional<LegalEntity> view = entry.map(e -> new LegalEntity(e.name(), e.legalFormAbbr(), e.legalFormName(),
                e.wayOfManagement(), e.wayOfRepresentation(), e.managers(), e.status(), TERMINAL.contains(e.status()),
                e.liquidationOrInsolvency()));
        // В журнала само кодът на ликвидацията и броят лица без ЕГН/ЛНЧ — без лични данни на управителите.
        String detail = entry.map(e -> (e.liquidationOrInsolvency() == null ? "" : ";" + e.liquidationOrInsolvency())
                + (e.signing().unidentifiedPeople() > 0 ? ";NOID=" + e.signing().unidentifiedPeople() : "")).orElse("");
        recordQuery(context.registryRecordId(),
                entry.map(e -> e.source()).orElse(RegistrySource.COMMERCIAL_REGISTER), registrationCode,
                view.map(v -> (v.terminal() ? "TERMINAL" : "FOUND") + detail).orElse("UNAVAILABLE"), actor);
        return view;
    }

    @Override
    public SubjectStatus checkPersonAlive(String identifier, String identifierType, LookupContext context, Actor actor) {
        if (!naturalPersonLookupEnabled) {
            return SubjectStatus.OK; // изключено -> отваря пътя, не блокира
        }
        if (!BgNationalIdentifiers.isRegixVerifiableType(identifierType)) {
            return SubjectStatus.OK; // трети тип идентификатор — няма RegiX справка
        }
        boolean lnch = !"EGN".equalsIgnoreCase(identifierType);
        RegistrySource source = lnch ? RegistrySource.FOREIGNER_REGISTRY : RegistrySource.CIVIL_REGISTRY;
        try {
            boolean terminal = (lnch ? foreignerRegistryPort.lookup(identifier, context).map(r -> TERMINAL.contains(r.status()))
                    : civilRegistryPort.lookup(identifier, context).map(r -> TERMINAL.contains(r.status())))
                    .orElse(false);
            recordQuery(context.registryRecordId(), source, identifier, terminal ? "TERMINAL" : "OK", actor);
            return terminal ? SubjectStatus.TERMINAL : SubjectStatus.OK;
        } catch (RuntimeException ex) {
            log.warn("RegiX недостъпен при проверка за жизненост ({}): {}", source, ex.toString());
            recordQuery(context.registryRecordId(), source, identifier, "UNAVAILABLE", actor);
            return SubjectStatus.UNAVAILABLE;
        }
    }

    @Override
    public EntityStatus checkEntityAlive(String registrationCode, LookupContext context, Actor actor) {
        if (skipTr) {
            // skip-tr бута lookup() само през БУЛСТАТ, който е винаги ACTIVE — не можем да потвърдим
            // жизненост, затова блокираме (UNAVAILABLE), вместо мълчаливо да върнем OK.
            log.warn("checkEntityAlive пропусната заради trbg.regix.skip-tr=true — не може да се "
                    + "потвърди статус за {}", registrationCode);
            recordQuery(context.registryRecordId(), RegistrySource.COMMERCIAL_REGISTER, registrationCode,
                    "UNAVAILABLE", actor);
            return new EntityStatus(SubjectStatus.UNAVAILABLE, false, List.of());
        }
        try {
            Optional<CommercialRegisterEntry> entry = commercialRegisterPort.lookup(registrationCode, context);
            boolean terminal = entry.map(e -> TERMINAL.contains(e.status())).orElse(false);
            recordQuery(context.registryRecordId(), RegistrySource.COMMERCIAL_REGISTER, registrationCode,
                    terminal ? "TERMINAL" : "OK", actor);
            return new EntityStatus(terminal ? SubjectStatus.TERMINAL : SubjectStatus.OK, entry.isPresent(),
                    entry.map(CommercialRegisterEntry::representativeNationalIds).orElse(List.of()),
                    entry.map(CommercialRegisterEntry::signing).orElse(null),
                    entry.map(e -> e.managers().stream().filter(Manager::isForeign).toList()).orElse(List.of()));
        } catch (RuntimeException ex) {
            log.warn("RegiX недостъпен при проверка за жизненост (ЮЛ): {}", ex.toString());
            recordQuery(context.registryRecordId(), RegistrySource.COMMERCIAL_REGISTER, registrationCode,
                    "UNAVAILABLE", actor);
            return new EntityStatus(SubjectStatus.UNAVAILABLE, false, List.of());
        }
    }

    // --- помощни -------------------------------------------------------------------------------

    private static <T> Optional<T> safe(Supplier<Optional<T>> call) {
        try {
            return call.get();
        } catch (RuntimeException ex) {
            log.warn("Външен регистър недостъпен: {}", ex.toString());
            return Optional.empty();
        }
    }

    private void recordQuery(RegistryIdentifier registryRecordId, RegistrySource source, String queryKey,
                              String outcome, Actor actor) {
        RegistryIdentifier aggregate = registryRecordId != null ? registryRecordId : PRE_REGISTRATION_AGGREGATE;
        var event = new ExternalRegistryQueried(
                UUID.randomUUID(), aggregate, Instant.now(), actor, source, queryKey, outcome);
        String payload = PayloadJson.serialize(new QueryPayload(source, queryKey, outcome));
        journal.append(event, payload);
        // Справката е извършена и при отказано подаване (чл. 12, ал. 2 ЗППИ): ако транзакцията на
        // извикващия се отмени, записваме я наново. След отмяната, а не в паралелна транзакция по
        // време на нея — заключването на веригата (М12) се държи до края на външната транзакция.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        afterRollback.executeWithoutResult(tx -> journal.append(event, payload));
                    }
                }
            });
        }
    }

    private record QueryPayload(RegistrySource source, String queryKey, String outcome) {
    }
}
