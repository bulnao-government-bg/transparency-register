package bg.bulnao.trbg.m03.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ReconciliationRunJpaRepository extends JpaRepository<ReconciliationRunEntity, UUID> {

    List<ReconciliationRunEntity> findAllByOrderByStartedAtDesc();

    List<ReconciliationRunEntity> findByStatus(String status);
}
