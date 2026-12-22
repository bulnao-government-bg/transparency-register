package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.m08.domain.PartnerApiClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PartnerApiClientRepository {

    PartnerApiClient save(PartnerApiClient client);

    Optional<PartnerApiClient> findByClientId(String clientId);

    Optional<PartnerApiClient> findByAuthorityBodyCode(String authorityBodyCode);

    List<PartnerApiClient> findAll();

    /** Записва само {@code last_used_at}, и то ако клиентът още е активен и със същата тайна.
     * {@code false} — деактивиран или ротиран след прочитането му; нищо не е променено. */
    boolean recordUsage(UUID id, String secretHash, Instant at);
}
