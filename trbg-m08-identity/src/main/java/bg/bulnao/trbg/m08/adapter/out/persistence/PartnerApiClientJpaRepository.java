package bg.bulnao.trbg.m08.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface PartnerApiClientJpaRepository extends JpaRepository<PartnerApiClientEntity, UUID> {

    Optional<PartnerApiClientEntity> findByClientId(String clientId);

    Optional<PartnerApiClientEntity> findByAuthorityBodyCode(String authorityBodyCode);

    @Modifying
    @Query("update PartnerApiClientEntity c set c.lastUsedAt = :at "
            + "where c.id = :id and c.active = true and c.secretHash = :secretHash")
    int recordUsage(@Param("id") UUID id, @Param("secretHash") String secretHash, @Param("at") Instant at);
}
