package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "deregistration_document")
public class DeregistrationDocumentEntity {

    @Id
    private UUID id;
    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;
    @Column(nullable = false)
    private String kind;
    @Column(name = "signer_identifier")
    private String signerIdentifier;
    private String label;
    private String sha256;
    @Column(nullable = false)
    private byte[] content;
    @Column(name = "signature_valid")
    private Boolean signatureValid;
    @Column(name = "failure_reason")
    private String failureReason;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected DeregistrationDocumentEntity() {
    }

    public DeregistrationDocumentEntity(UUID id, UUID requestId, String kind, String signerIdentifier, String label,
                                        String sha256, byte[] content, Boolean signatureValid, String failureReason,
                                        Instant createdAt) {
        this.id = id;
        this.requestId = requestId;
        this.kind = kind;
        this.signerIdentifier = signerIdentifier;
        this.label = label;
        this.sha256 = sha256;
        this.content = content;
        this.signatureValid = signatureValid;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getRequestId() { return requestId; }
    public String getKind() { return kind; }
    public String getSignerIdentifier() { return signerIdentifier; }
    public String getLabel() { return label; }
    public String getSha256() { return sha256; }
    public byte[] getContent() { return content; }
    public Boolean getSignatureValid() { return signatureValid; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
}
