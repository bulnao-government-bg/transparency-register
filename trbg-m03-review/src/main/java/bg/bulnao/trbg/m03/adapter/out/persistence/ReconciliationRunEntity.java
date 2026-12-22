package bg.bulnao.trbg.m03.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_run")
class ReconciliationRunEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    UUID id;

    @Column(name = "kind", nullable = false, length = 16)
    String kind;

    @Column(name = "status", nullable = false, length = 16)
    String status;

    @Column(name = "started_by", nullable = false, length = 128)
    String startedBy;

    @Column(name = "started_at", nullable = false)
    Instant startedAt;

    @Column(name = "finished_at")
    Instant finishedAt;

    @Column(name = "total", nullable = false)
    int total;

    @Column(name = "processed", nullable = false)
    int processed;

    @Column(name = "applied_by", length = 128)
    String appliedBy;

    @Column(name = "applied_at")
    Instant appliedAt;

    protected ReconciliationRunEntity() {
    }
}
