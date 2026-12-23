package bg.bulnao.trbg.partner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface PartnerRequestRepository extends JpaRepository<PartnerRequestEntity, UUID> {

    Optional<PartnerRequestEntity> findByClientIdAndIdempotencyKey(String clientId, String idempotencyKey);

    /** {@code @Transactional} е задължителна: наследената транзакция за методите на интерфейса е само за четене. */
    @Transactional
    long deleteByCreatedAtBefore(Instant before);
}
