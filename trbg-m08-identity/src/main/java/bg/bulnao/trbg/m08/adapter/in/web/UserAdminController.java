package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.m08.port.out.UserAccountSummary;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Административно управление на потребители — само за системния
 * {@code ADMINISTRATOR} (виж {@code SecurityConfig}: {@code /api/v1/admin/**}
 * изисква {@code ROLE_ADMINISTRATOR}). Съзнателно изложено единствено през
 * {@code trbg-web-backoffice} — Администраторът работи само в back-office
 * (по изрично искане на потребителя), не и в публичния портал.
 *
 * <p>Одобрението на заявки за "Администратор на институция по чл. 5"
 * ({@link Actor.Role#INSTITUTION_ADMIN}) минава оттук (виж {@code /pending}
 * + {@code /approve}/{@code /reject}). Самото управление на потребители,
 * скоупнато за конкретна институция от одобрения институционален
 * администратор, е следваща итерация (Фаза 2 — Calendar User), не тук.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
class UserAdminController {

    private final UserAccountService userAccountService;

    UserAdminController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping
    List<UserAccountResponse> list(@RequestParam(required = false) String status) {
        RegistrationStatus filter = status == null ? null : RegistrationStatus.valueOf(status.toUpperCase());
        return userAccountService.list(filter).stream().map(UserAdminController::toResponse).toList();
    }

    /** Опашка за одобрение — заявки за INSTITUTION_ADMIN, чакащи решение. */
    @GetMapping("/pending")
    List<UserAccountResponse> pending() {
        return userAccountService.list(RegistrationStatus.PENDING_APPROVAL).stream()
                .map(UserAdminController::toResponse).toList();
    }

    @PostMapping("/{id}/approve")
    UserAccountResponse approve(@PathVariable UUID id) {
        return toResponse(userAccountService.approve(id, CurrentActor.require()));
    }

    @PostMapping("/{id}/reject")
    UserAccountResponse reject(@PathVariable UUID id, @RequestBody RejectRequest request) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw new DomainException("Мотивите за отказ са задължителни.");
        }
        return toResponse(userAccountService.reject(id, request.reason(), CurrentActor.require()));
    }

    @PostMapping("/{id}/activate")
    UserAccountResponse activate(@PathVariable UUID id) {
        return toResponse(userAccountService.setActive(id, true, CurrentActor.require()));
    }

    @PostMapping("/{id}/deactivate")
    UserAccountResponse deactivate(@PathVariable UUID id) {
        return toResponse(userAccountService.setActive(id, false, CurrentActor.require()));
    }

    /** Служебно създаване на потребител (напр. AUDIT_OFFICE_OFFICIAL/ADMINISTRATOR) — веднага активен. */
    @PostMapping
    UserAccountResponse provision(@RequestBody ProvisionRequest request) {
        UserAccount account = userAccountService.provision(requireAssignableRole(request.role()),
                request.personIdentifier(), request.fullName(), request.authorityBodyCode(), CurrentActor.require());
        return toResponse(account);
    }

    /** Служебна редакция на имена/роля/институция — НЕ на ЕГН/ЛНЧ (login ключът остава непроменен). */
    @PutMapping("/{id}")
    UserAccountResponse update(@PathVariable UUID id, @RequestBody UpdateRequest request) {
        UserAccount account = userAccountService.update(id, request.fullName(), requireAssignableRole(request.role()),
                request.authorityBodyCode(), CurrentActor.require());
        return toResponse(account);
    }

    /** {@code Actor.Role.valueOf(...)}, но отхвърля {@link Actor.Role#UNKNOWN} — то е чисто
     * read-path fallback за вече премахнати роли (виж javadoc-а му), никога не бива да се
     * присвоява на нов/съществуващ акаунт. */
    private static Actor.Role requireAssignableRole(String role) {
        Actor.Role parsed;
        try {
            parsed = Actor.Role.valueOf(role);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new DomainException("Непозната роля: " + role);
        }
        if (parsed == Actor.Role.UNKNOWN) {
            throw new DomainException("UNKNOWN не е валидна роля за присвояване.");
        }
        return parsed;
    }

    /** Заповедта за упълномощаване, приложена от заявител за INSTITUTION_ADMIN — за преглед преди одобрение. */
    @GetMapping("/{id}/authorization-document")
    ResponseEntity<byte[]> authorizationDocument(@PathVariable UUID id) {
        return userAccountService.authorizationOrderDocument(id)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_PDF)
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"authorization-order.pdf\"")
                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static UserAccountResponse toResponse(UserAccount account) {
        return new UserAccountResponse(account.id().toString(), account.username(), account.role().name(),
                account.fullName(), account.personIdentifier(), account.active(),
                account.registrationStatus().name(), account.authorityBodyCode(), account.createdAt().toString(),
                account.authorizationOrderDocument().isPresent(), account.rejectionReason().orElse(null));
    }

    private static UserAccountResponse toResponse(UserAccountSummary s) {
        return new UserAccountResponse(s.id().toString(), s.username(), Actor.Role.parse(s.role()).name(), s.fullName(),
                s.personIdentifier(), s.active(), s.registrationStatus(), s.authorityBodyCode(),
                s.createdAt().toString(), s.hasAuthorizationOrder(), s.rejectionReason());
    }

    record ProvisionRequest(String role, String personIdentifier, String fullName, String authorityBodyCode) {
    }

    record UpdateRequest(String fullName, String role, String authorityBodyCode) {
    }

    record RejectRequest(String reason) {
    }

    record UserAccountResponse(String id, String username, String role, String fullName, String personIdentifier,
                                boolean active, String registrationStatus, String authorityBodyCode,
                                String createdAt, boolean hasAuthorizationDocument, String rejectionReason) {
    }
}
