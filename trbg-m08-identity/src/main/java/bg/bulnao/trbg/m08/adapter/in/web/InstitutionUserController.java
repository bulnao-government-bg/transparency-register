package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Самообслужване за одобрен "Администратор на институция по чл. 5"
 * ({@code Actor.Role.INSTITUTION_ADMIN}) — управлява {@code CALENDAR_USER}
 * потребители САМО за собствената си институция. Достъпен през
 * {@code trbg-web-public} (self-service зона), НЕ back-office — за разлика
 * от {@code UserAdminController} (системен {@code ADMINISTRATOR}, само
 * back-office). Ограничен до {@code ROLE_INSTITUTION_ADMIN} в
 * {@code SecurityConfig}; институционалният scope ({@code authorityBodyCode})
 * се взима от текущата сесия, НЕ от request body — клиентът не може да
 * поиска достъп до чужда институция дори с манипулиран payload.
 */
@RestController
@RequestMapping("/api/v1/institution/users")
class InstitutionUserController {

    private final UserAccountService userAccountService;

    InstitutionUserController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping
    List<UserAccountResponse> list() {
        return userAccountService.listForInstitution(CurrentActor.currentAuthorityBodyCode()).stream()
                .map(InstitutionUserController::toResponse).toList();
    }

    @PostMapping
    UserAccountResponse create(@RequestBody CreateRequest request) {
        UserAccount account = userAccountService.createCalendarUser(CurrentActor.currentAuthorityBodyCode(),
                request.personIdentifier(), request.fullName(), CurrentActor.require());
        return toResponse(account);
    }

    /** Редакция на имена — НЕ на ЕГН/ЛНЧ (login ключът остава непроменен). */
    @PutMapping("/{id}")
    UserAccountResponse update(@PathVariable UUID id, @RequestBody UpdateRequest request) {
        UserAccount account = userAccountService.updateCalendarUser(CurrentActor.currentAuthorityBodyCode(), id,
                request.fullName(), CurrentActor.require());
        return toResponse(account);
    }

    @PostMapping("/{id}/activate")
    UserAccountResponse activate(@PathVariable UUID id) {
        return toResponse(userAccountService.setActive(CurrentActor.currentAuthorityBodyCode(), id, true, CurrentActor.require()));
    }

    @PostMapping("/{id}/deactivate")
    UserAccountResponse deactivate(@PathVariable UUID id) {
        return toResponse(userAccountService.setActive(CurrentActor.currentAuthorityBodyCode(), id, false, CurrentActor.require()));
    }

    private static UserAccountResponse toResponse(UserAccount account) {
        return new UserAccountResponse(account.id().toString(), account.username(), account.fullName(),
                account.personIdentifier(), account.active(), account.createdAt());
    }

    record CreateRequest(String personIdentifier, String fullName) {
    }

    record UpdateRequest(String fullName) {
    }

    record UserAccountResponse(String id, String username, String fullName, String personIdentifier,
                                boolean active, java.time.Instant createdAt) {
    }
}
