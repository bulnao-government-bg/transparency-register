package bg.bulnao.trbg.m03.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ReconciliationItemJpaRepository extends JpaRepository<ReconciliationItemEntity, UUID> {

    List<ReconciliationItemEntity> findByRunIdOrderBySubjectName(UUID runId);
}
