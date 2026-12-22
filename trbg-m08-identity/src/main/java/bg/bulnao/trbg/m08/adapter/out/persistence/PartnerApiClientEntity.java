package bg.bulnao.trbg.m08.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "partner_api_client")
public class PartnerApiClientEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "client_id", nullable = false, unique = true, updatable = false, length = 64)
    private String clientId;

    @Column(name = "secret_hash", nullable = false, length = 100)
    private String secretHash;

    @Column(name = "authority_body_code", nullable = false, unique = true, updatable = false, length = 64)
    private String authorityBodyCode;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    @Column(name = "secret_rotated_at", nullable = false)
    private Instant secretRotatedAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected PartnerApiClientEntity() {
    }

    public PartnerApiClientEntity(UUID id, String clientId, String secretHash, String authorityBodyCode,
                                   boolean active, Instant createdAt, String createdBy, Instant secretRotatedAt,
                                   Instant lastUsedAt) {
        this.id = id;
        this.clientId = clientId;
        this.secretHash = secretHash;
        this.authorityBodyCode = authorityBodyCode;
        this.active = active;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.secretRotatedAt = secretRotatedAt;
        this.lastUsedAt = lastUsedAt;
    }

    public UUID getId() { return id; }
    public String getClientId() { return clientId; }
    public String getSecretHash() { return secretHash; }
    public String getAuthorityBodyCode() { return authorityBodyCode; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
    public Instant getSecretRotatedAt() { return secretRotatedAt; }
    public Instant getLastUsedAt() { return lastUsedAt; }
}
