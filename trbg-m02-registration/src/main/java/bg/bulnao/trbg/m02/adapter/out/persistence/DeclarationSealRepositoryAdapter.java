package bg.bulnao.trbg.m02.adapter.out.persistence;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
class DeclarationSealRepositoryAdapter implements DeclarationSealRepository {

    private final DeclarationSealJpaRepository jpaRepository;

    DeclarationSealRepositoryAdapter(DeclarationSealJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<Seal> find(RegistryIdentifier registryRecordId, String signerIdentifier) {
        return jpaRepository.findById(new DeclarationSealEntity.Key(registryRecordId.asUuid(), signerIdentifier))
                .map(e -> new Seal(e.getHash(), e.getDocument(), e.getSealedAt()));
    }

    @Override
    public void save(RegistryIdentifier registryRecordId, String signerIdentifier, String hash, byte[] document) {
        // save() върху съставен ключ = merge: замества предишния печат на същия подписващ.
        jpaRepository.save(new DeclarationSealEntity(
                registryRecordId.asUuid(), signerIdentifier, hash, document, Instant.now()));
    }
}
