package bg.bulnao.trbg.m05.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface DraftActJpaRepository extends JpaRepository<DraftActEntity, UUID> {

    List<DraftActEntity> findByRegisteredByAuthorityBodyCode(String authorityBodyCode);
}
