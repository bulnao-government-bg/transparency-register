package bg.bulnao.trbg.m02.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface DeclarationAttachmentJpaRepository extends JpaRepository<DeclarationAttachmentEntity, UUID> {

    List<DeclarationAttachmentEntity> findByDeclarationId(UUID declarationId);
}
