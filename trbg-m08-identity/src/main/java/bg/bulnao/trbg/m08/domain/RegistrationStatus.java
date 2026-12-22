package bg.bulnao.trbg.m08.domain;

/**
 * Статус на регистрацията на потребител за вход — отделен от {@link UserAccount#active()}
 * (което гейтва самия вход/isEnabled). Въведен за ролите в
 * {@link UserAccount#APPROVAL_REQUIRED_ROLES} (в момента само
 * {@code INSTITUTION_ADMIN}): заявката стои {@code PENDING_APPROVAL} (и
 * {@code active=false}) до решение на системния {@code ADMINISTRATOR}.
 */
public enum RegistrationStatus {
    /** Потребителят е активен/одобрен — обичайното състояние за всички останали роли. */
    ACTIVE,
    /** Заявка за роля, изискваща одобрение — чака решение в опашката на Администратора. */
    PENDING_APPROVAL,
    /** Заявката е отказана от Администратора — потребителят остава неактивен трайно. */
    REJECTED
}
