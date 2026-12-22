package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.port.in.ManagePartnerApiClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Самообслужване за одобрен INSTITUTION_ADMIN — управлява ЕДИНСТВЕНИЯ партньорски
 * API клиент на собствената си институция по чл. 5. Достъпен през trbg-web-public
 * (self-service зона), НЕ back-office. Институционалният scope се взима от сесията,
 * не от request body (по модел на {@link InstitutionUserController}).
 * client_secret се връща само веднъж — при създаване или ротация.
 */
@RestController
@RequestMapping("/api/v1/institution/partner-client")
class PartnerApiClientController {

    private final ManagePartnerApiClient managePartnerApiClient;

    PartnerApiClientController(ManagePartnerApiClient managePartnerApiClient) {
        this.managePartnerApiClient = managePartnerApiClient;
    }

    /** Клиентът на институцията (без тайната), или 404 ако още не е създаден. */
    @GetMapping
    ResponseEntity<ClientResponse> current() {
        return managePartnerApiClient.findForInstitution(CurrentActor.currentAuthorityBodyCode())
                .map(PartnerApiClientController::toResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    ResponseEntity<CredentialsResponse> create() {
        var issued = managePartnerApiClient.create(CurrentActor.currentAuthorityBodyCode(),
                CurrentActor.currentUsername(), CurrentActor.require());
        return ResponseEntity.status(HttpStatus.CREATED).body(toCredentials(issued));
    }

    @PostMapping("/rotate-secret")
    CredentialsResponse rotateSecret() {
        return toCredentials(managePartnerApiClient.rotateSecret(CurrentActor.currentAuthorityBodyCode(), CurrentActor.require()));
    }

    @PostMapping("/activate")
    ClientResponse activate() {
        return toResponse(managePartnerApiClient.setActive(CurrentActor.currentAuthorityBodyCode(), true, CurrentActor.require()));
    }

    @PostMapping("/deactivate")
    ClientResponse deactivate() {
        return toResponse(managePartnerApiClient.setActive(CurrentActor.currentAuthorityBodyCode(), false, CurrentActor.require()));
    }

    private static ClientResponse toResponse(PartnerApiClient c) {
        return new ClientResponse(c.clientId(), c.authorityBodyCode(), c.active(), c.createdAt(), c.createdBy(),
                c.secretRotatedAt());
    }

    private static CredentialsResponse toCredentials(ManagePartnerApiClient.IssuedCredentials issued) {
        return new CredentialsResponse(issued.clientId(), issued.clientSecret(), issued.authorityBodyCode(),
                issued.issuedAt());
    }

    record ClientResponse(String clientId, String authorityBodyCode, boolean active, java.time.Instant createdAt,
                           String createdBy, java.time.Instant secretRotatedAt) {
    }

    /** Връща се веднъж — clientSecret не се пази и не може да бъде показан повторно. */
    record CredentialsResponse(String clientId, String clientSecret, String authorityBodyCode,
                                java.time.Instant issuedAt) {
    }
}
