package bg.bulnao.trbg.m03.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_item")
class ReconciliationItemEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    UUID id;

    @Column(name = "run_id", nullable = false, updatable = false)
    UUID runId;

    @Column(name = "registry_record_id", nullable = false)
    UUID registryRecordId;

    @Column(name = "subject_name", nullable = false, length = 512)
    String subjectName;

    @Column(name = "record_modified_at")
    Instant recordModifiedAt;

    @Column(name = "deregistration_reason", length = 512)
    String deregistrationReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposed_representatives")
    String proposedRepresentatives;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "changes", nullable = false)
    String changes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "notes", nullable = false)
    String notes;

    @Column(name = "decision", nullable = false, length = 16)
    String decision;

    @Column(name = "decision_note", length = 512)
    String decisionNote;

    protected ReconciliationItemEntity() {
    }
}
