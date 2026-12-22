package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.Decision;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;
import bg.bulnao.trbg.m03.domain.ReconciliationRun.Kind;
import bg.bulnao.trbg.m03.domain.ReconciliationRun.Status;
import bg.bulnao.trbg.m03.port.in.ReconcileExternalRegistries;
import bg.bulnao.trbg.m03.port.out.ReconciliationRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Пускания на равнението с първичните регистри: обиколката на RegiX тече във фонов режим и
 * само записва плана ({@link ReconciliationPlanner}); промените се прилагат отделно — по
 * избор от прегледа ({@link #apply}) или всички наведнъж при автоматичното пускане.
 *
 * <p>Нито обиколката, нито прилагането са {@code @Transactional}: всяка
 * {@code deregisterOfficially}/{@code changeParticulars} си има собствена транзакция в М01 —
 * обща транзакция би rollback-нала всички легитимни действия заради DomainException от една
 * партида и би държала connection през стотици HTTP извиквания към М09.
 */
@Service
public class ReconciliationService implements ReconcileExternalRegistries {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    static final String ALREADY_RUNNING = "Вече тече равнение.";
    static final String STALE_NOTE = "Партидата е променена след прегледа — пуснете ново равнение.";

    private final ReconciliationRunRepository runs;
    private final ReconciliationPlanner planner;
    private final FindRegistryRecord findRegistryRecord;
    private final ChangeParticulars changeParticulars;
    private final DeregisterRegistryRecord deregisterRegistryRecord;
    private final Executor executor;

    // ponytail: една нишка в паметта + synchronized — вярно само при ЕДНА инстанция на приложението
    // (DB индексът ux_reconciliation_run_running пази от две RUNNING и при повече); при хоризонтално
    // мащабиране — разпределено заключване/опашка.
    @Autowired
    public ReconciliationService(ReconciliationRunRepository runs, ReconciliationPlanner planner,
                                 FindRegistryRecord findRegistryRecord, ChangeParticulars changeParticulars,
                                 DeregisterRegistryRecord deregisterRegistryRecord) {
        this(runs, planner, findRegistryRecord, changeParticulars, deregisterRegistryRecord,
                Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "m03-reconciliation");
                    t.setDaemon(true);
                    return t;
                }));
    }

    ReconciliationService(ReconciliationRunRepository runs, ReconciliationPlanner planner,
                          FindRegistryRecord findRegistryRecord, ChangeParticulars changeParticulars,
                          DeregisterRegistryRecord deregisterRegistryRecord, Executor executor) {
        this.runs = runs;
        this.planner = planner;
        this.findRegistryRecord = findRegistryRecord;
        this.changeParticulars = changeParticulars;
        this.deregisterRegistryRecord = deregisterRegistryRecord;
        this.executor = executor;
    }

    @Override
    public UUID startPreview(Actor actor) {
        return start(Kind.MANUAL, actor);
    }

    @Override
    public void runAutomatically() {
        start(Kind.AUTO, Actor.AutomatedSystem.TRBG);
    }

    private synchronized UUID start(Kind kind, Actor actor) {
        if (!runs.findByStatus(Status.RUNNING).isEmpty()) {
            throw new DomainException(ALREADY_RUNNING);
        }
        List<RegistryRecord> records = findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED);
        ReconciliationRun run;
        try {
            run = runs.save(new ReconciliationRun(UUID.randomUUID(), kind, Status.RUNNING, actorName(actor),
                    Instant.now(), null, records.size(), 0, null, null));
        } catch (DataIntegrityViolationException e) {
            throw new DomainException(ALREADY_RUNNING, e);
        }
        for (ReconciliationRun ready : runs.findByStatus(Status.PREVIEW_READY)) {
            runs.save(withStatus(ready, Status.SUPERSEDED, ready.finishedAt()));
        }
        ReconciliationRun started = run;
        executor.execute(() -> walk(started, records, actor));
        return run.id();
    }

    private void walk(ReconciliationRun run, List<RegistryRecord> records, Actor actor) {
        try {
            int processed = 0;
            for (RegistryRecord record : records) {
                try {
                    planner.plan(run.id(), record, actor).ifPresent(runs::saveItem);
                } catch (DomainException e) {
                    log.warn("Партида {} пропусната в равнение {}: {}", record.id(), run.id(), e.getMessage());
                }
                processed++;
                run = runs.save(new ReconciliationRun(run.id(), run.kind(), run.status(), run.startedBy(),
                        run.startedAt(), null, run.total(), processed, null, null));
            }
            run = runs.save(withStatus(run, Status.PREVIEW_READY, Instant.now()));
            if (run.kind() == Kind.AUTO) {
                Set<RegistryIdentifier> all = runs.items(run.id()).stream()
                        .filter(ReconciliationItem::actionable).map(ReconciliationItem::recordId)
                        .collect(Collectors.toSet());
                apply(run.id(), all, actor);
            }
        } catch (RuntimeException e) {
            log.error("Равнение {} прекъснато с грешка.", run.id(), e);
            runs.save(withStatus(run, Status.FAILED, Instant.now()));
        }
    }

    @Override
    public List<ReconciliationRun> runs() {
        return runs.findAllNewestFirst();
    }

    @Override
    public Optional<RunDetail> run(UUID runId) {
        return runs.findById(runId).map(run -> new RunDetail(run, runs.items(runId)));
    }

    /** Синхронно, в нишката на заявката — ползва запазения план, без справки в RegiX.
     * {@code synchronized}, за да не приложат две едновременни заявки един и същ преглед
     * (втората би отбелязала вече приложените партиди като остарели). */
    @Override
    public synchronized void apply(UUID runId, Set<RegistryIdentifier> selected, Actor actor) {
        ReconciliationRun run = runs.findById(runId)
                .orElseThrow(() -> new DomainException("Пускането на равнението не е намерено."));
        if (run.status() != Status.PREVIEW_READY) {
            throw new DomainException("Пускането не може да се приложи — прегледът не е готов, вече е приложен или е отменен.");
        }
        for (ReconciliationItem item : runs.items(runId)) {
            // Само чакащите: след частичен неуспех повторното прилагане не пренаписва вече приложените.
            if (item.actionable() && item.decision() == Decision.PENDING) {
                runs.saveItem(decide(runId, item, selected, actor));
            }
        }
        runs.save(new ReconciliationRun(run.id(), run.kind(), Status.APPLIED, run.startedBy(), run.startedAt(),
                run.finishedAt(), run.total(), run.processed(), actorName(actor), Instant.now()));
    }

    private ReconciliationItem decide(UUID runId, ReconciliationItem item, Set<RegistryIdentifier> selected, Actor actor) {
        if (!selected.contains(item.recordId())) {
            return decided(item, Decision.POSTPONED, null);
        }
        RegistryRecord fresh = findRegistryRecord.findById(item.recordId()).orElse(null);
        if (fresh == null || fresh.status() != RegistrationStatus.REGISTERED
                || !Objects.equals(fresh.lastModifiedAt(), item.recordModifiedAt())) {
            return decided(item, Decision.SKIPPED_STALE, STALE_NOTE);
        }
        try {
            if (item.deregistrationReason().isPresent()) {
                // Идентификаторът на пускането — в причината (журнал М12 + известие до собственика),
                // за да се проследи заличаването до отчета; причината не е публична.
                deregisterRegistryRecord.deregisterOfficially(fresh.id(),
                        item.deregistrationReason().get() + " (М03 равнение " + runId + ")", actor);
            } else if (fresh.particulars() instanceof LegalEntityParticulars legal) {
                changeParticulars.changeParticulars(fresh.id(),
                        withProposedRepresentatives(legal, item.proposedRegixRepresentatives().orElseThrow()),
                        fresh.principal(), fresh.policyAreas(), fresh.areaOfInterest(), actor,
                        "М03 равнение " + runId + " — синхронизация на законни представители по ЕИК "
                                + legal.identity().identifier() + " от ТР/БУЛСТАТ.");
            } else {
                return decided(item, Decision.SKIPPED_STALE, STALE_NOTE);
            }
            return decided(item, Decision.APPLIED, null);
        } catch (RuntimeException e) {
            // Не само DomainException: непредвидена грешка в М01 не бива да оставя прегледа наполовина приложен.
            log.warn("Партида {} не е приложена в равнение {}: {}", item.recordId(), runId, e.getMessage(), e);
            return decided(item, Decision.FAILED, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    /** Ръчните представители — от прясно презаредената партида; законните — предложените. Ръчно
     * въведен чужденец със същото име като предложения от регистъра се заменя (без дубликат). */
    static LegalEntityParticulars withProposedRepresentatives(LegalEntityParticulars legal, List<Person> proposed) {
        Set<String> proposedForeign = proposed.stream().filter(ReconciliationService::isForeign)
                .map(p -> ReconciliationPlanner.syncKey(p.identifierType(), p.identifier(), p.fullName()))
                .collect(Collectors.toSet());
        List<Person> updated = new ArrayList<>(legal.representatives().stream()
                .filter(Person::isManuallyEntered)
                .filter(p -> !(isForeign(p) && proposedForeign.contains(
                        ReconciliationPlanner.syncKey(p.identifierType(), p.identifier(), p.fullName()))))
                .toList());
        updated.addAll(proposed);
        return new LegalEntityParticulars(legal.identity(), updated, legal.email(), legal.mobilePhone(), legal.numPersons());
    }

    private static boolean isForeign(Person p) {
        return "OTHER".equalsIgnoreCase(p.identifierType());
    }

    /** Рестарт по време на обиколка: нишката я няма, пускането иначе би останало вечно RUNNING
     * и би блокирало следващото. */
    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedRuns() {
        for (ReconciliationRun run : runs.findByStatus(Status.RUNNING)) {
            log.warn("Равнение {} е прекъснато от рестарт на приложението — маркира се като неуспешно.", run.id());
            runs.save(withStatus(run, Status.FAILED, Instant.now()));
        }
    }

    private static ReconciliationRun withStatus(ReconciliationRun r, Status status, Instant finishedAt) {
        return new ReconciliationRun(r.id(), r.kind(), status, r.startedBy(), r.startedAt(), finishedAt,
                r.total(), r.processed(), r.appliedBy(), r.appliedAt());
    }

    /** Колоната {@code decision_note} е VARCHAR(512); пълният текст на грешка остава в лога. */
    private static final int MAX_DECISION_NOTE = 512;

    private static ReconciliationItem decided(ReconciliationItem i, Decision decision, String note) {
        if (note != null && note.length() > MAX_DECISION_NOTE) {
            note = note.substring(0, MAX_DECISION_NOTE - 1) + "…";
        }
        return new ReconciliationItem(i.id(), i.runId(), i.recordId(), i.subjectName(), i.recordModifiedAt(),
                i.deregistrationReason(), i.proposedRegixRepresentatives(), i.changes(), i.notes(), decision, note);
    }

    /** Огледално на {@code ContentPageService#editorName}. */
    private static String actorName(Actor actor) {
        return switch (actor) {
            case Actor.Person p -> p.identifier();
            case Actor.AutomatedSystem s -> s.name();
            case Actor.InstitutionSystem i -> i.authorityBodyCode();
        };
    }
}
