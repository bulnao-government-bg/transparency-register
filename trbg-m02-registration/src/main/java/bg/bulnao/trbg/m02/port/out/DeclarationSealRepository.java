package bg.bulnao.trbg.m02.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.Optional;

/** Запечатаната декларация за подписване — по една на (партида, подписващ). */
public interface DeclarationSealRepository {

    Optional<Seal> find(RegistryIdentifier registryRecordId, String signerIdentifier);

    /** Замества предишния печат за същия подписващ. */
    void save(RegistryIdentifier registryRecordId, String signerIdentifier, String hash, byte[] document);

    record Seal(String hash, byte[] document, Instant sealedAt) {
    }
}
