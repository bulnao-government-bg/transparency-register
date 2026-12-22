package bg.bulnao.trbg.m02.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface DeregistrationRequestJpaRepository extends JpaRepository<DeregistrationRequestEntity, UUID> {

    Optional<DeregistrationRequestEntity> findFirstByRegistryRecordIdOrderByCreatedAtDesc(UUID registryRecordId);

    List<DeregistrationRequestEntity> findByStatus(String status);

    @Query("select e.registryRecordId from DeregistrationRequestEntity e where e.id = :id")
    Optional<UUID> findRecordIdById(@Param("id") UUID id);
}
