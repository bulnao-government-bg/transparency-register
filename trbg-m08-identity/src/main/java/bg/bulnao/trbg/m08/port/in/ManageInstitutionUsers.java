package bg.bulnao.trbg.m08.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.UserAccount;

import java.util.List;
import java.util.UUID;

/**
 * Управление на потребители в рамките на СОБСТВЕНАТА институция по чл. 5 —
 * достъпно само за одобрен {@code INSTITUTION_ADMIN} (виж
 * {@code InstitutionUserController} + {@code SecurityConfig}). За разлика от
 * {@link ManageUserAccounts} (системен {@code ADMINISTRATOR}, вижда всички),
 * тук всеки метод приема изрично {@code callerAuthorityBodyCode} и проверява
 * собствеността на всеки засегнат потребител спрямо него — предотвратява
 * институционален админ да чете/пипа потребители на друга институция дори ако
 * познае UUID.
 */
public interface ManageInstitutionUsers {

    /** Само {@code CALENDAR_USER} потребители, скоупнати за {@code callerAuthorityBodyCode}. */
    List<UserAccount> listForInstitution(String callerAuthorityBodyCode);

    /** Създава нов {@code CALENDAR_USER} потребител за {@code callerAuthorityBodyCode}, веднага активен. */
    UserAccount createCalendarUser(String callerAuthorityBodyCode, String personIdentifier, String fullName, Actor actor);

    /** Редакция на имена на вече съществуващ {@code CALENDAR_USER} потребител от собствената институция — НЕ на ЕГН/ЛНЧ. */
    UserAccount updateCalendarUser(String callerAuthorityBodyCode, UUID accountId, String fullName, Actor actor);

    UserAccount setActive(String callerAuthorityBodyCode, UUID accountId, boolean active, Actor actor);
}
