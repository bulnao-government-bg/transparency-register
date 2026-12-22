package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "declaration_attachment")
public class DeclarationAttachmentEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "declaration_id", nullable = false, updatable = false)
    private UUID declarationId;

    @Column(name = "description", updatable = false, length = 256)
    private String description;

    @Column(name = "document", nullable = false, updatable = false)
    private byte[] document;

    protected DeclarationAttachmentEntity() {
    }

    public DeclarationAttachmentEntity(UUID id, UUID declarationId, String description, byte[] document) {
        this.id = id;
        this.declarationId = declarationId;
        this.description = description;
        this.document = document;
    }

    public UUID getId() { return id; }
    public UUID getDeclarationId() { return declarationId; }
    public String getDescription() { return description; }
    public byte[] getDocument() { return document; }
}
