package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "declaration")
public class DeclarationEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "registry_record_id", nullable = false, updatable = false)
    private UUID registryRecordId;

    @Column(name = "declarant_full_name", nullable = false, updatable = false, length = 256)
    private String declarantFullName;

    @Column(name = "declarant_national_id", nullable = false, updatable = false, length = 32)
    private String declarantNationalId;

    @Column(name = "capacity", nullable = false, updatable = false, length = 32)
    private String capacity;

    @Column(name = "signature_format", nullable = false, updatable = false, length = 16)
    private String signatureFormat;

    @Column(name = "signature_valid", nullable = false, updatable = false)
    private boolean signatureValid;

    @Column(name = "signer_identity", updatable = false, length = 256)
    private String signerIdentity;

    @Column(name = "signing_time", updatable = false)
    private Instant signingTime;

    @Column(name = "failure_reason", updatable = false, length = 512)
    private String failureReason;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    /** Пълномощно (PDF) — само за декларации от упълномощено лице (виж миграция V5). */
    @Column(name = "authorization_document")
    private byte[] authorizationDocument;

    /** Самата подписана декларация (PDF) — само за декларации от упълномощено лице
     * (виж миграция V19). Self-sign декларациите нямат прикачен файл. */
    @Column(name = "document")
    private byte[] document;

    protected DeclarationEntity() {
    }

    public DeclarationEntity(UUID id, UUID registryRecordId, String declarantFullName, String declarantNationalId,
                              String capacity, String signatureFormat, boolean signatureValid, String signerIdentity,
                              Instant signingTime, String failureReason, Instant submittedAt,
                              byte[] authorizationDocument, byte[] document) {
        this.id = id;
        this.registryRecordId = registryRecordId;
        this.declarantFullName = declarantFullName;
        this.declarantNationalId = declarantNationalId;
        this.capacity = capacity;
        this.signatureFormat = signatureFormat;
        this.signatureValid = signatureValid;
        this.signerIdentity = signerIdentity;
        this.signingTime = signingTime;
        this.failureReason = failureReason;
        this.submittedAt = submittedAt;
        this.authorizationDocument = authorizationDocument;
        this.document = document;
    }

    public UUID getId() { return id; }
    public UUID getRegistryRecordId() { return registryRecordId; }
    public String getDeclarantFullName() { return declarantFullName; }
    public String getDeclarantNationalId() { return declarantNationalId; }
    public String getCapacity() { return capacity; }
    public String getSignatureFormat() { return signatureFormat; }
    public boolean isSignatureValid() { return signatureValid; }
    public String getSignerIdentity() { return signerIdentity; }
    public Instant getSigningTime() { return signingTime; }
    public String getFailureReason() { return failureReason; }
    public Instant getSubmittedAt() { return submittedAt; }
    public byte[] getAuthorizationDocument() { return authorizationDocument; }
    public byte[] getDocument() { return document; }
}
