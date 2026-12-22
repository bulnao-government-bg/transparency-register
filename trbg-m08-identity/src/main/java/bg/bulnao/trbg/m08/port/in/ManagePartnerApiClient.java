package bg.bulnao.trbg.m08.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.PartnerApiClient;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Управление на партньорския API клиент на институция по чл. 5 — от одобрен
 * INSTITUTION_ADMIN за собствената му институция (institutional scope от сесията,
 * не от request body). Точно един клиент на институция.
 */
public interface ManagePartnerApiClient {

    /** Клиентът на институцията, ако вече е създаден (без тайната). */
    Optional<PartnerApiClient> findForInstitution(String authorityBodyCode);

    /** Всички клиенти — само за надзорния изглед на системния ADMINISTRATOR. */
    List<PartnerApiClient> findAll();

    /**
     * Създава клиента (ако още няма) и връща plain тайната — тя не се пази и не може
     * да бъде показана повторно.
     * @throws bg.bulnao.trbg.kernel.DomainException ако вече съществува клиент за тази институция
     */
    IssuedCredentials create(String authorityBodyCode, String createdBy, Actor actor);

    /** Ротира тайната на съществуващия клиент и връща новата plain стойност. */
    IssuedCredentials rotateSecret(String authorityBodyCode, Actor actor);

    /** Деактивира/активира клиента. При деактивация издадените токени спират да важат до 10 мин (TTL). */
    PartnerApiClient setActive(String authorityBodyCode, boolean active, Actor actor);

    /** Аварийно деактивиране от системния ADMINISTRATOR по client_id (надзорния изглед). */
    PartnerApiClient deactivateByClientId(String clientId, Actor actor);

    /** Еднократно връщаните креденшъли при създаване/ротация. */
    record IssuedCredentials(String clientId, String clientSecret, String authorityBodyCode, Instant issuedAt) {
    }
}
