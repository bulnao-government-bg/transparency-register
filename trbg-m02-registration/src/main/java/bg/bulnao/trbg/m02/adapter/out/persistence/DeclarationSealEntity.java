package bg.bulnao.trbg.m02.adapter.out.persistence;

import jakarta.persistence.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "declaration_seal")
@IdClass(DeclarationSealEntity.Key.class)
public class DeclarationSealEntity {

    public static class Key implements Serializable {
        private UUID registryRecordId;
        private String signerIdentifier;

        public Key() {
        }

        public Key(UUID registryRecordId, String signerIdentifier) {
            this.registryRecordId = registryRecordId;
            this.signerIdentifier = signerIdentifier;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && Objects.equals(registryRecordId, k.registryRecordId)
                    && Objects.equals(signerIdentifier, k.signerIdentifier);
        }

        @Override
        public int hashCode() {
            return Objects.hash(registryRecordId, signerIdentifier);
        }
    }

    @Id
    @Column(name = "registry_record_id", nullable = false, updatable = false)
    private UUID registryRecordId;

    @Id
    @Column(name = "signer_identifier", nullable = false, updatable = false, length = 32)
    private String signerIdentifier;

    @Column(name = "hash", nullable = false, length = 64)
    private String hash;

    @Column(name = "document", nullable = false)
    private byte[] document;

    @Column(name = "sealed_at", nullable = false)
    private Instant sealedAt;

    protected DeclarationSealEntity() {
    }

    public DeclarationSealEntity(UUID registryRecordId, String signerIdentifier, String hash, byte[] document,
                                  Instant sealedAt) {
        this.registryRecordId = registryRecordId;
        this.signerIdentifier = signerIdentifier;
        this.hash = hash;
        this.document = document;
        this.sealedAt = sealedAt;
    }

    public String getHash() { return hash; }
    public byte[] getDocument() { return document; }
    public Instant getSealedAt() { return sealedAt; }
}
