package bg.bulnao.trbg.m03.domain;

import java.time.Instant;
import java.util.UUID;

/** Едно пускане на равнението с първичните регистри (ръчно или автоматично). */
public record ReconciliationRun(UUID id, Kind kind, Status status, String startedBy, Instant startedAt,
                                Instant finishedAt, int total, int processed, String appliedBy, Instant appliedAt) {

    public enum Kind { MANUAL, AUTO }

    public enum Status { RUNNING, PREVIEW_READY, APPLIED, SUPERSEDED, FAILED }
}
