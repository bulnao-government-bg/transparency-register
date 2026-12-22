package bg.bulnao.trbg.m02.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface DeclarationJpaRepository extends JpaRepository<DeclarationEntity, UUID> {


    Optional<DeclarationEntity> findFirstByRegistryRecordIdAndSignatureValidTrueOrderBySubmittedAtDesc(
            UUID registryRecordId);
}
