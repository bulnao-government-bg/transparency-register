package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.Decision;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;
import bg.bulnao.trbg.m03.domain.ReconciliationRun.Status;
import bg.bulnao.trbg.m03.port.out.ReconciliationRunRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ReconciliationServiceTest {

    private static final Actor ADMIN = new Actor.Person("admin", Actor.Role.ADMINISTRATOR);
    private static final Instant PREVIEWED = Instant.parse("2026-11-01T10:00:00Z");
    private static final String STALE = "Партидата е променена след прегледа — пуснете ново равнение.";

    private final InMemoryRuns runs = new InMemoryRuns();
    private final ReconciliationPlanner planner = mock(ReconciliationPlanner.class);
    private final FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
    private final ChangeParticulars changeParticulars = mock(ChangeParticulars.class);
    private final DeregisterRegistryRecord deregisterRegistryRecord = mock(DeregisterRegistryRecord.class);

    private ReconciliationService service(Executor executor) {
        return new ReconciliationService(runs, planner, findRegistryRecord, changeParticulars,
                deregisterRegistryRecord, executor);
    }

    /** Партидата в БД и предложението по нея — по подразбиране синхронизация на представителите. */
    private RegistryRecord registered(RegistryRecord record) {
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        return record;
    }

    private void stubRegistered(RegistryRecord... records) {
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(records));
    }

    private void proposeSync(RegistryRecord record, Person... proposed) {
        when(planner.plan(any(), eq(record), any())).thenAnswer(inv -> Optional.of(item(inv.getArgument(0), record,
                Optional.empty(), Optional.of(List.of(proposed)), List.of())));
    }

    private void proposeDeregistration(RegistryRecord record, String reason) {
        when(planner.plan(any(), eq(record), any())).thenAnswer(inv -> Optional.of(item(inv.getArgument(0), record,
                Optional.of(reason), Optional.empty(), List.of())));
    }

    private void noteOnly(RegistryRecord record, String note) {
        when(planner.plan(any(), eq(record), any())).thenAnswer(inv -> Optional.of(item(inv.getArgument(0), record,
                Optional.empty(), Optional.empty(), List.of(note))));
    }

    private static ReconciliationItem item(UUID runId, RegistryRecord record, Optional<String> reason,
                                           Optional<List<Person>> proposal, List<String> notes) {
        return new ReconciliationItem(UUID.randomUUID(), runId, record.id(), record.id().toString(),
                record.lastModifiedAt(), reason, proposal, List.of(), notes, Decision.PENDING, null);
    }

    @Test
    void second_preview_while_running_is_rejected() {
        List<Runnable> queued = new ArrayList<>();
        ReconciliationService service = service(queued::add);
        stubRegistered();

        service.startPreview(ADMIN);

        assertThatThrownBy(() -> service.startPreview(ADMIN))
                .isInstanceOf(DomainException.class).hasMessage("Вече тече равнение.");
        assertThat(queued).hasSize(1);
        assertThat(runs.findByStatus(Status.RUNNING)).hasSize(1);
    }

    @Test
    void new_preview_supersedes_ready_one() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord record = registered(legalEntityRecord(PREVIEWED));
        stubRegistered(record);
        proposeSync(record, regixRep("2222222222"));

        UUID first = service.startPreview(ADMIN);
        UUID second = service.startPreview(ADMIN);

        assertThat(runs.findById(first).orElseThrow().status()).isEqualTo(Status.SUPERSEDED);
        ReconciliationRun run = runs.findById(second).orElseThrow();
        assertThat(run.status()).isEqualTo(Status.PREVIEW_READY);
        assertThat(run.kind()).isEqualTo(ReconciliationRun.Kind.MANUAL);
        assertThat(run.startedBy()).isEqualTo("admin");
        assertThat(run.total()).isEqualTo(1);
        assertThat(run.processed()).isEqualTo(1);
        assertThat(run.finishedAt()).isNotNull();
        assertThat(service.run(second).orElseThrow().items()).hasSize(1);
        assertThatThrownBy(() -> service.apply(first, Set.of(record.id()), ADMIN)).isInstanceOf(DomainException.class);
    }

    @Test
    void apply_skips_record_modified_after_preview() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord previewed = legalEntityRecord(PREVIEWED);
        stubRegistered(previewed);
        proposeSync(previewed, regixRep("2222222222"));
        UUID runId = service.startPreview(ADMIN);
        // Собственикът е редактирал партидата след прегледа.
        when(findRegistryRecord.findById(previewed.id()))
                .thenReturn(Optional.of(withModified(previewed, PREVIEWED.plusSeconds(60))));

        service.apply(runId, Set.of(previewed.id()), ADMIN);

        ReconciliationItem item = service.run(runId).orElseThrow().items().get(0);
        assertThat(item.decision()).isEqualTo(Decision.SKIPPED_STALE);
        assertThat(item.decisionNote()).isEqualTo(STALE);
        verify(changeParticulars, never()).changeParticulars(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void apply_postpones_unselected() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord record = registered(legalEntityRecord(PREVIEWED));
        stubRegistered(record);
        proposeDeregistration(record, "причина");
        UUID runId = service.startPreview(ADMIN);

        service.apply(runId, Set.of(), ADMIN);

        var detail = service.run(runId).orElseThrow();
        assertThat(detail.items().get(0).decision()).isEqualTo(Decision.POSTPONED);
        assertThat(detail.run().status()).isEqualTo(Status.APPLIED);
        assertThat(detail.run().appliedBy()).isEqualTo("admin");
        assertThat(detail.run().appliedAt()).isNotNull();
        verifyNoInteractions(deregisterRegistryRecord, changeParticulars);
    }

    @Test
    void apply_rejects_non_ready_run() {
        ReconciliationService service = service(r -> { }); // обиколката не стартира — остава RUNNING
        stubRegistered();
        UUID runId = service.startPreview(ADMIN);

        assertThatThrownBy(() -> service.apply(runId, Set.of(), ADMIN)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.apply(UUID.randomUUID(), Set.of(), ADMIN)).isInstanceOf(DomainException.class);
    }

    @Test
    void running_runs_are_failed_on_startup() {
        ReconciliationService service = service(Runnable::run);
        UUID id = UUID.randomUUID();
        runs.save(new ReconciliationRun(id, ReconciliationRun.Kind.MANUAL, Status.RUNNING, "admin",
                PREVIEWED, null, 10, 3, null, null));

        service.failInterruptedRuns();

        ReconciliationRun run = runs.findById(id).orElseThrow();
        assertThat(run.status()).isEqualTo(Status.FAILED);
        assertThat(run.finishedAt()).isNotNull();
    }

    @Test
    void automatic_run_applies_all_actionable_items() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord toDeregister = registered(legalEntityRecord(PREVIEWED));
        RegistryRecord toSync = legalEntityRecord(PREVIEWED);
        RegistryRecord infoOnly = registered(legalEntityRecord(PREVIEWED));
        stubRegistered(toDeregister, toSync, infoOnly);
        proposeDeregistration(toDeregister, "Служебно заличаване");
        proposeSync(toSync, regixRep("2222222222"));
        noteOnly(infoOnly, "Регистърът е недостъпен — партидата не е проверена.");
        // Презаредената партида (същият lastModifiedAt) носи ръчен представител и нов email —
        // прилагането ги пази, а REGIX представителите са предложените.
        LegalEntityParticulars legal = (LegalEntityParticulars) toSync.particulars();
        RegistryRecord freshSync = RegistryRecord.restore(toSync.id(), EntryType.LEGAL_ENTITY,
                new LegalEntityParticulars(legal.identity(), List.of(regixRep("1234567890"), manualRep("5555555555")),
                        "updated@example.bg", "+359888000000", 1),
                null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.REGISTERED,
                RegistrationNumber.generate(2026, "0500", 1, 2), null, null, null, null, PREVIEWED);
        when(findRegistryRecord.findById(toSync.id())).thenReturn(Optional.of(freshSync));

        service.runAutomatically();

        ReconciliationRun run = runs.findAllNewestFirst().get(0);
        assertThat(run.kind()).isEqualTo(ReconciliationRun.Kind.AUTO);
        assertThat(run.status()).isEqualTo(Status.APPLIED);
        assertThat(run.startedBy()).isEqualTo("trbg-system");
        assertThat(run.appliedBy()).isEqualTo("trbg-system");
        verify(deregisterRegistryRecord).deregisterOfficially(toDeregister.id(),
                "Служебно заличаване (М03 равнение " + run.id() + ")", Actor.AutomatedSystem.TRBG);
        ArgumentCaptor<Particulars> particulars = ArgumentCaptor.forClass(Particulars.class);
        ArgumentCaptor<String> note = ArgumentCaptor.forClass(String.class);
        verify(changeParticulars).changeParticulars(eq(toSync.id()), particulars.capture(), any(), any(), any(),
                eq(Actor.AutomatedSystem.TRBG), note.capture());
        LegalEntityParticulars applied = (LegalEntityParticulars) particulars.getValue();
        assertThat(applied.email()).isEqualTo("updated@example.bg");
        assertThat(applied.representatives()).extracting(Person::identifier)
                .containsExactlyInAnyOrder("5555555555", "2222222222");
        assertThat(note.getValue()).isEqualTo("М03 равнение " + run.id()
                + " — синхронизация на законни представители по ЕИК BG123 от ТР/БУЛСТАТ.");
        Map<RegistryIdentifier, Decision> decisions = new HashMap<>();
        service.run(run.id()).orElseThrow().items().forEach(i -> decisions.put(i.recordId(), i.decision()));
        assertThat(decisions).containsEntry(toDeregister.id(), Decision.APPLIED)
                .containsEntry(toSync.id(), Decision.APPLIED)
                .containsEntry(infoOnly.id(), Decision.PENDING);
    }

    @Test
    void apply_marks_item_failed_on_unexpected_exception_and_still_finishes() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord broken = registered(legalEntityRecord(PREVIEWED));
        RegistryRecord ok = registered(legalEntityRecord(PREVIEWED));
        stubRegistered(broken, ok);
        proposeDeregistration(broken, "причина 1");
        proposeDeregistration(ok, "причина 2");
        UUID runId = service.startPreview(ADMIN);
        doThrow(new IllegalStateException("optimistic lock")).when(deregisterRegistryRecord)
                .deregisterOfficially(eq(broken.id()), any(), any());

        service.apply(runId, Set.of(broken.id(), ok.id()), ADMIN);

        var detail = service.run(runId).orElseThrow();
        Map<RegistryIdentifier, ReconciliationItem> byRecord = new HashMap<>();
        detail.items().forEach(i -> byRecord.put(i.recordId(), i));
        assertThat(byRecord.get(broken.id()).decision()).isEqualTo(Decision.FAILED);
        assertThat(byRecord.get(broken.id()).decisionNote()).isEqualTo("optimistic lock");
        assertThat(byRecord.get(ok.id()).decision()).isEqualTo(Decision.APPLIED);
        assertThat(detail.run().status()).isEqualTo(Status.APPLIED);
    }

    /** Колоната decision_note е VARCHAR(512) — дълга грешка не бива да спира прилагането. */
    @Test
    void apply_shortens_a_long_error_to_fit_the_column() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord broken = registered(legalEntityRecord(PREVIEWED));
        stubRegistered(broken);
        proposeDeregistration(broken, "причина");
        UUID runId = service.startPreview(ADMIN);
        doThrow(new IllegalStateException("x".repeat(2000))).when(deregisterRegistryRecord)
                .deregisterOfficially(eq(broken.id()), any(), any());

        service.apply(runId, Set.of(broken.id()), ADMIN);

        assertThat(service.run(runId).orElseThrow().items()).singleElement()
                .satisfies(i -> assertThat(i.decisionNote()).hasSize(512).endsWith("…"));
    }

    @Test
    void apply_replaces_manual_foreigner_duplicated_by_registry_proposal() {
        ReconciliationService service = service(Runnable::run);
        RegistryRecord record = legalEntityRecord(PREVIEWED);
        stubRegistered(record);
        Person regixForeign = new Person("OTHER", "1975-08-02", "Жолт", Optional.empty(), "Бакшай", Optional.of("REGIX"));
        proposeSync(record, regixForeign);
        UUID runId = service.startPreview(ADMIN);
        LegalEntityParticulars legal = (LegalEntityParticulars) record.particulars();
        Person manualForeign = new Person("OTHER", "", "Жолт", Optional.empty(), "Бакшай", Optional.of("MANUAL"));
        RegistryRecord fresh = RegistryRecord.restore(record.id(), EntryType.LEGAL_ENTITY,
                new LegalEntityParticulars(legal.identity(), List.of(manualForeign, manualRep("5555555555")),
                        legal.email(), legal.mobilePhone(), 1),
                null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.REGISTERED,
                RegistrationNumber.generate(2026, "0500", 1, 2), null, null, null, null, PREVIEWED);
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(fresh));

        service.apply(runId, Set.of(record.id()), ADMIN);

        ArgumentCaptor<Particulars> particulars = ArgumentCaptor.forClass(Particulars.class);
        verify(changeParticulars).changeParticulars(eq(record.id()), particulars.capture(), any(), any(), any(), any(), any());
        assertThat(((LegalEntityParticulars) particulars.getValue()).representatives())
                .extracting(Person::identifier, p -> p.source().orElse(""))
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("5555555555", "MANUAL"),
                        org.assertj.core.groups.Tuple.tuple("1975-08-02", "REGIX"));
    }

    private static Person regixRep(String identifier) {
        return new Person("EGN", identifier, "Иван", Optional.empty(), "Иванов", Optional.of("REGIX"));
    }

    private static Person manualRep(String identifier) {
        return new Person("EGN", identifier, "Мария", Optional.empty(), "Петрова", Optional.of("MANUAL"));
    }

    private static final List<String> POLICY_AREAS = List.of("09");
    private static final List<String> AREA_OF_INTEREST = List.of("1400");
    private static final List<DraftActReference> DRAFT_ACTS =
            List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));

    private static RegistryRecord legalEntityRecord(Instant modifiedAt) {
        EntityIdentity identity = new EntityIdentity("BG", "Агенция по вписванията", "BG123", "ACME EOOD");
        Particulars particulars = new LegalEntityParticulars(
                identity, List.of(regixRep("1234567890")), "acme@example.bg", "+359888000000", 1);
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY,
                particulars, null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 2), null, null, null,
                null, modifiedAt);
    }

    private static RegistryRecord withModified(RegistryRecord r, Instant modifiedAt) {
        return RegistryRecord.restore(r.id(), r.entryType(), r.particulars(), r.principal().orElse(null),
                r.policyAreas(), r.areaOfInterest(), DRAFT_ACTS, r.status(), RegistrationNumber.generate(2026, "0500", 1, 2),
                null, null, null, null, modifiedAt);
    }

    /** Fake {@link ReconciliationRunRepository} в паметта. */
    private static final class InMemoryRuns implements ReconciliationRunRepository {
        private final Map<UUID, ReconciliationRun> runs = new LinkedHashMap<>();
        private final Map<UUID, ReconciliationItem> items = new LinkedHashMap<>();

        @Override
        public ReconciliationRun save(ReconciliationRun run) {
            runs.put(run.id(), run);
            return run;
        }

        @Override
        public Optional<ReconciliationRun> findById(UUID id) {
            return Optional.ofNullable(runs.get(id));
        }

        @Override
        public List<ReconciliationRun> findAllNewestFirst() {
            List<ReconciliationRun> all = new ArrayList<>(runs.values());
            Collections.reverse(all);
            return all;
        }

        @Override
        public List<ReconciliationRun> findByStatus(Status status) {
            return runs.values().stream().filter(r -> r.status() == status).toList();
        }

        @Override
        public ReconciliationItem saveItem(ReconciliationItem item) {
            items.put(item.id(), item);
            return item;
        }

        @Override
        public List<ReconciliationItem> items(UUID runId) {
            return items.values().stream().filter(i -> i.runId().equals(runId))
                    .sorted(Comparator.comparing(ReconciliationItem::subjectName)).toList();
        }
    }
}
