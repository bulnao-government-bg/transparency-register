package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "declaration_signature")
public class DeclarationSignatureEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "declaration_id", nullable = false, updatable = false)
    private UUID declarationId;

    @Column(name = "signer_identifier", nullable = false, updatable = false, length = 32)
    private String signerIdentifier;

    @Column(name = "signer_full_name", nullable = false, updatable = false, length = 256)
    private String signerFullName;

    @Column(name = "signature_valid", nullable = false, updatable = false)
    private boolean signatureValid;

    @Column(name = "signer_identity", updatable = false, length = 256)
    private String signerIdentity;

    @Column(name = "failure_reason", updatable = false, length = 512)
    private String failureReason;

    @Column(name = "document", nullable = false, updatable = false)
    private byte[] document;

    protected DeclarationSignatureEntity() {
    }

    public DeclarationSignatureEntity(UUID id, UUID declarationId, String signerIdentifier, String signerFullName,
                                       boolean signatureValid, String signerIdentity, String failureReason,
                                       byte[] document) {
        this.id = id;
        this.declarationId = declarationId;
        this.signerIdentifier = signerIdentifier;
        this.signerFullName = signerFullName;
        this.signatureValid = signatureValid;
        this.signerIdentity = signerIdentity;
        this.failureReason = failureReason;
        this.document = document;
    }

    public UUID getId() { return id; }
    public UUID getDeclarationId() { return declarationId; }
    public String getSignerIdentifier() { return signerIdentifier; }
    public String getSignerIdentity() { return signerIdentity; }
    public String getSignerFullName() { return signerFullName; }
    public byte[] getDocument() { return document; }
}
