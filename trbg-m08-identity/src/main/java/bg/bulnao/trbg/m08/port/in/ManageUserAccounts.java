package bg.bulnao.trbg.m08.port.in;

import bg.bulnao.trbg.m08.port.out.UserAccountSummary;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;

import java.util.List;
import java.util.UUID;

/**
 * Административно управление на потребители — ограничено до
 * системния {@code ADMINISTRATOR} (виж {@code UserAdminController} +
 * {@code SecurityConfig}, back-office-only по искане на потребителя).
 */
public interface ManageUserAccounts {

    List<UserAccountSummary> list(RegistrationStatus statusFilter);

    UserAccount approve(UUID accountId, Actor actor);

    UserAccount reject(UUID accountId, String reason, Actor actor);

    UserAccount setActive(UUID accountId, boolean active, Actor actor);

    /** Служебно създаване на потребител (напр. AUDIT_OFFICE_OFFICIAL/ADMINISTRATOR) — веднага активен.
     * {@code authorityBodyCode} е задължителен за INSTITUTION_ADMIN и се пренебрегва за другите роли;
     * CALENDAR_USER се създава само от администратора на институцията ({@link ManageInstitutionUsers}). */
    UserAccount provision(Actor.Role role, String personIdentifier, String fullName, String authorityBodyCode,
                          Actor actor);

    /** Служебна редакция на имена/роля/институция — НЕ на ЕГН/ЛНЧ (виж {@code UserAccount#withAdminEdit}). */
    UserAccount update(UUID accountId, String fullName, Actor.Role role, String authorityBodyCode, Actor actor);

    /** PDF заповедта за упълномощаване на чакаща INSTITUTION_ADMIN заявка, ако е приложена. */
    java.util.Optional<byte[]> authorizationOrderDocument(UUID accountId);
}
