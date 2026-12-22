package bg.bulnao.trbg.partner;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
class PartnerRequestStoreAdapter implements PartnerRequestStore {

    private final PartnerRequestRepository repository;

    PartnerRequestStoreAdapter(PartnerRequestRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<PartnerRequestEntity> find(String clientId, String idempotencyKey) {
        return repository.findByClientIdAndIdempotencyKey(clientId, idempotencyKey);
    }

    @Override
    public PartnerRequestEntity reserve(String clientId, String idempotencyKey, String requestHash,
                                        String operatorReference) {
        // saveAndFlush → UNIQUE нарушението гърми ТУК (не при commit), за да го хванем в apply().
        return repository.saveAndFlush(
                PartnerRequestEntity.pending(clientId, idempotencyKey, requestHash, operatorReference, Instant.now()));
    }

    @Override
    public void complete(PartnerRequestEntity entity, int responseStatus, String responseBody) {
        entity.complete(responseStatus, responseBody);
        repository.saveAndFlush(entity);
    }

    @Override
    public void release(PartnerRequestEntity entity) {
        repository.delete(entity);
    }

    @Override
    public int deleteOlderThan(Instant before) {
        return (int) repository.deleteByCreatedAtBefore(before);
    }
}
