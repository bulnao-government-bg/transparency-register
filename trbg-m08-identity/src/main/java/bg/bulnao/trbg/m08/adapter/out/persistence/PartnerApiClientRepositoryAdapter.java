package bg.bulnao.trbg.m08.adapter.out.persistence;

import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.port.out.PartnerApiClientRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class PartnerApiClientRepositoryAdapter implements PartnerApiClientRepository {

    private final PartnerApiClientJpaRepository jpaRepository;

    PartnerApiClientRepositoryAdapter(PartnerApiClientJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public PartnerApiClient save(PartnerApiClient client) {
        // saveAndFlush → нарушение на UNIQUE (authority_body_code / client_id) гърми ТУК,
        // за да го хване PartnerApiClientService.create, а не при commit (→ 500).
        jpaRepository.saveAndFlush(new PartnerApiClientEntity(client.id(), client.clientId(), client.secretHash(),
                client.authorityBodyCode(), client.active(), client.createdAt(), client.createdBy(),
                client.secretRotatedAt(), client.lastUsedAt().orElse(null)));
        return client;
    }

    @Override
    public Optional<PartnerApiClient> findByClientId(String clientId) {
        return jpaRepository.findByClientId(clientId).map(PartnerApiClientRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<PartnerApiClient> findByAuthorityBodyCode(String authorityBodyCode) {
        return jpaRepository.findByAuthorityBodyCode(authorityBodyCode).map(PartnerApiClientRepositoryAdapter::toDomain);
    }

    @Override
    public List<PartnerApiClient> findAll() {
        return jpaRepository.findAll().stream().map(PartnerApiClientRepositoryAdapter::toDomain).toList();
    }

    @Override
    public boolean recordUsage(UUID id, String secretHash, Instant at) {
        return jpaRepository.recordUsage(id, secretHash, at) == 1;
    }

    private static PartnerApiClient toDomain(PartnerApiClientEntity e) {
        return PartnerApiClient.restore(e.getId(), e.getClientId(), e.getSecretHash(), e.getAuthorityBodyCode(),
                e.isActive(), e.getCreatedAt(), e.getCreatedBy(), e.getSecretRotatedAt(),
                java.util.Optional.ofNullable(e.getLastUsedAt()));
    }
}
