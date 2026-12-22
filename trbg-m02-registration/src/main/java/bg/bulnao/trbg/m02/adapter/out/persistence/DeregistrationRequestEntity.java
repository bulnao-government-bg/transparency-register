package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deregistration_request")
public class DeregistrationRequestEntity {

    @Id
    private UUID id;
    @Column(name = "registry_record_id", nullable = false, updatable = false)
    private UUID registryRecordId;
    @Column(nullable = false)
    private String status;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "status_since", nullable = false)
    private Instant statusSince;
    private String capacity;
    @Column(name = "review_note")
    private String reviewNote;
    private String instructions;
    @Column(name = "escalated_at")
    private Instant escalatedAt;

    protected DeregistrationRequestEntity() {
    }

    public DeregistrationRequestEntity(UUID id, UUID registryRecordId, String status, Instant createdAt,
                                       Instant statusSince, String capacity, String reviewNote, String instructions,
                                       Instant escalatedAt) {
        this.id = id;
        this.registryRecordId = registryRecordId;
        this.status = status;
        this.createdAt = createdAt;
        this.statusSince = statusSince;
        this.capacity = capacity;
        this.reviewNote = reviewNote;
        this.instructions = instructions;
        this.escalatedAt = escalatedAt;
    }

    public UUID getId() { return id; }
    public UUID getRegistryRecordId() { return registryRecordId; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStatusSince() { return statusSince; }
    public String getCapacity() { return capacity; }
    public String getReviewNote() { return reviewNote; }
    public String getInstructions() { return instructions; }
    public Instant getEscalatedAt() { return escalatedAt; }
}
