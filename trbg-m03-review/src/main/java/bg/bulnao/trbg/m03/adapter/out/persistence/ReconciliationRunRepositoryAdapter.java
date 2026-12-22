package bg.bulnao.trbg.m03.adapter.out.persistence;

import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.RepresentativeChange;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;
import bg.bulnao.trbg.m03.port.out.ReconciliationRunRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class ReconciliationRunRepositoryAdapter implements ReconciliationRunRepository {

    private final ReconciliationRunJpaRepository runs;
    private final ReconciliationItemJpaRepository items;

    ReconciliationRunRepositoryAdapter(ReconciliationRunJpaRepository runs, ReconciliationItemJpaRepository items) {
        this.runs = runs;
        this.items = items;
    }

    @Override
    public ReconciliationRun save(ReconciliationRun run) {
        return toDomain(runs.save(toEntity(run)));
    }

    @Override
    public Optional<ReconciliationRun> findById(UUID id) {
        return runs.findById(id).map(ReconciliationRunRepositoryAdapter::toDomain);
    }

    @Override
    public List<ReconciliationRun> findAllNewestFirst() {
        return runs.findAllByOrderByStartedAtDesc().stream().map(ReconciliationRunRepositoryAdapter::toDomain).toList();
    }

    @Override
    public List<ReconciliationRun> findByStatus(ReconciliationRun.Status status) {
        return runs.findByStatus(status.name()).stream().map(ReconciliationRunRepositoryAdapter::toDomain).toList();
    }

    @Override
    public ReconciliationItem saveItem(ReconciliationItem item) {
        return toDomain(items.save(toEntity(item)));
    }

    @Override
    public List<ReconciliationItem> items(UUID runId) {
        return items.findByRunIdOrderBySubjectName(runId).stream()
                .map(ReconciliationRunRepositoryAdapter::toDomain).toList();
    }

    static ReconciliationRunEntity toEntity(ReconciliationRun r) {
        var e = new ReconciliationRunEntity();
        e.id = r.id();
        e.kind = r.kind().name();
        e.status = r.status().name();
        e.startedBy = r.startedBy();
        e.startedAt = r.startedAt();
        e.finishedAt = r.finishedAt();
        e.total = r.total();
        e.processed = r.processed();
        e.appliedBy = r.appliedBy();
        e.appliedAt = r.appliedAt();
        return e;
    }

    static ReconciliationRun toDomain(ReconciliationRunEntity e) {
        return new ReconciliationRun(e.id, ReconciliationRun.Kind.valueOf(e.kind),
                ReconciliationRun.Status.valueOf(e.status), e.startedBy, e.startedAt, e.finishedAt,
                e.total, e.processed, e.appliedBy, e.appliedAt);
    }

    static ReconciliationItemEntity toEntity(ReconciliationItem i) {
        var e = new ReconciliationItemEntity();
        e.id = i.id();
        e.runId = i.runId();
        e.registryRecordId = i.recordId().asUuid();
        e.subjectName = i.subjectName();
        e.recordModifiedAt = i.recordModifiedAt();
        e.deregistrationReason = i.deregistrationReason().orElse(null);
        e.proposedRepresentatives = i.proposedRegixRepresentatives()
                .map(p -> PayloadJson.serialize(new PersonList(p))).orElse(null);
        e.changes = PayloadJson.serialize(new ChangeList(i.changes()));
        e.notes = PayloadJson.serialize(new StringList(i.notes()));
        e.decision = i.decision().name();
        e.decisionNote = i.decisionNote();
        return e;
    }

    static ReconciliationItem toDomain(ReconciliationItemEntity e) {
        return new ReconciliationItem(e.id, e.runId, RegistryIdentifier.of(e.registryRecordId), e.subjectName,
                e.recordModifiedAt, Optional.ofNullable(e.deregistrationReason),
                Optional.ofNullable(e.proposedRepresentatives)
                        .map(j -> PayloadJson.deserialize(j, PersonList.class).items()),
                PayloadJson.deserialize(e.changes, ChangeList.class).items(),
                PayloadJson.deserialize(e.notes, StringList.class).items(),
                ReconciliationItem.Decision.valueOf(e.decision), e.decisionNote);
    }

    /** Обвивки — {@code PayloadJson} работи с {@code Class<T>}, не с generic колекции. */
    private record PersonList(List<Person> items) {
    }

    private record ChangeList(List<RepresentativeChange> items) {
    }

    private record StringList(List<String> items) {
    }
}
