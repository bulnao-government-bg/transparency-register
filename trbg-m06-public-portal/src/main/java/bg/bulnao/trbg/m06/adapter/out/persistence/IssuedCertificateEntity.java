package bg.bulnao.trbg.m06.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "issued_certificate")
public class IssuedCertificateEntity {

    @Id
    @Column(name = "verification_code", nullable = false, updatable = false)
    private UUID verificationCode;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String snapshotJson;

    /** Виж V27__m06_certificate_document.sql — партидата, за която е издадено (за
     * "намери последното удостоверение на тази партида"), и самият генериран PDF. */
    @Column(name = "registry_record_id", updatable = false)
    private UUID registryRecordId;

    @Column(name = "document", updatable = false)
    private byte[] document;

    protected IssuedCertificateEntity() {
    }

    public IssuedCertificateEntity(UUID verificationCode, Instant issuedAt, String snapshotJson,
                                    UUID registryRecordId, byte[] document) {
        this.verificationCode = verificationCode;
        this.issuedAt = issuedAt;
        this.snapshotJson = snapshotJson;
        this.registryRecordId = registryRecordId;
        this.document = document;
    }

    public UUID getVerificationCode() { return verificationCode; }
    public Instant getIssuedAt() { return issuedAt; }
    public String getSnapshotJson() { return snapshotJson; }
    public UUID getRegistryRecordId() { return registryRecordId; }
    public byte[] getDocument() { return document; }
}
