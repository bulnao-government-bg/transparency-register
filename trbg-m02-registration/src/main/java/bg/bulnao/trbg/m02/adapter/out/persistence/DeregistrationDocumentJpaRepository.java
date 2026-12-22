package bg.bulnao.trbg.m02.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DeregistrationDocumentJpaRepository extends JpaRepository<DeregistrationDocumentEntity, UUID> {

    List<DeregistrationDocumentEntity> findByRequestId(UUID requestId);

    Optional<DeregistrationDocumentEntity> findFirstByRequestIdAndKindAndSignerIdentifier(
            UUID requestId, String kind, String signerIdentifier);
}
