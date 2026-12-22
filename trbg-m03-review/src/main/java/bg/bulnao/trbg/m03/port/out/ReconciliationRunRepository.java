package bg.bulnao.trbg.m03.port.out;

import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReconciliationRunRepository {

    ReconciliationRun save(ReconciliationRun run);

    Optional<ReconciliationRun> findById(UUID id);

    List<ReconciliationRun> findAllNewestFirst();

    List<ReconciliationRun> findByStatus(ReconciliationRun.Status status);

    ReconciliationItem saveItem(ReconciliationItem item);

    /** Подредени по {@code subjectName}. */
    List<ReconciliationItem> items(UUID runId);
}
