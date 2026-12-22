package bg.bulnao.trbg.partner;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface PartnerRequestRepository extends JpaRepository<PartnerRequestEntity, UUID> {

    Optional<PartnerRequestEntity> findByClientIdAndIdempotencyKey(String clientId, String idempotencyKey);

    /** Derived delete — SimpleJpaRepository го изпълнява в собствена транзакция (за разлика от
     * {@code @Modifying @Query}, което иска външна транзакция). */
    long deleteByCreatedAtBefore(Instant before);
}
