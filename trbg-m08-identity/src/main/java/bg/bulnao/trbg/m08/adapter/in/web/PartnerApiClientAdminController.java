package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.port.in.ManagePartnerApiClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Надзорен изглед на системния ADMINISTRATOR над ВСИЧКИ партньорски API клиенти
 * (back-office, {@code /api/v1/admin/**} → hasRole ADMINISTRATOR в SecurityConfig).
 * Само преглед + аварийно деактивиране; създаването/ротацията е на INSTITUTION_ADMIN.
 */
@RestController
@RequestMapping("/api/v1/admin/partner-clients")
class PartnerApiClientAdminController {

    private final ManagePartnerApiClient managePartnerApiClient;

    PartnerApiClientAdminController(ManagePartnerApiClient managePartnerApiClient) {
        this.managePartnerApiClient = managePartnerApiClient;
    }

    @GetMapping
    List<ClientView> list() {
        return managePartnerApiClient.findAll().stream().map(PartnerApiClientAdminController::toView).toList();
    }

    @PostMapping("/{clientId}/deactivate")
    ClientView deactivate(@PathVariable String clientId) {
        return toView(managePartnerApiClient.deactivateByClientId(clientId, CurrentActor.require()));
    }

    private static ClientView toView(PartnerApiClient c) {
        return new ClientView(c.clientId(), c.authorityBodyCode(), c.active(), c.createdAt(), c.createdBy(),
                c.secretRotatedAt(), c.lastUsedAt().orElse(null));
    }

    record ClientView(String clientId, String authorityBodyCode, boolean active, java.time.Instant createdAt,
                       String createdBy, java.time.Instant secretRotatedAt, java.time.Instant lastUsedAt) {
    }
}
