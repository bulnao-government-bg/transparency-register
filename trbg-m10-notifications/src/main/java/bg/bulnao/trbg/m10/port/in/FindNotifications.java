package bg.bulnao.trbg.m10.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationPage;
import bg.bulnao.trbg.m10.domain.NotificationStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Справка за изпратени съобщения — вътрешната пощенска кутия на профила се чете оттук. */
public interface FindNotifications {

    Optional<Notification> findById(RegistryIdentifier id);

    List<Notification> findByRegistryRecordId(RegistryIdentifier registryRecordId);

    /** Вътрешната кутия (без е-писмата) по няколко партиди наведнъж. */
    List<Notification> findInboxByRegistryRecordIds(List<RegistryIdentifier> registryRecordIds);

    /** Служебната опашка за известия по вътрешна роля (напр. "нова партида очаква преглед"). */
    List<Notification> findByRole(Actor.Role role);

    /** Известия без изрична цел в канал INTERNAL_INBOX — видими за всеки логнат потребител,
     * показват се във всеки inbox. EMAIL без цел са лични и не се връщат. */
    List<Notification> findWithoutTarget();

    /** ID-та на известията от {@code notificationIds}, вече отбелязани като прочетени от {@code accountId}. */
    Set<RegistryIdentifier> findReadNotificationIds(UUID accountId, List<RegistryIdentifier> notificationIds);

    /** Брой непрочетени съобщения за баджа в навигацията — сборът на трите взаимно изключващи
     * се източника, които inbox-ите показват: известия без изрична цел, служебната опашка по
     * {@code role} и известията по {@code accessibleRecordIds} (партидите на потребителя),
     * минус вече прочетените от {@code accountId}. */
    long countUnreadForInbox(UUID accountId, Actor.Role role, List<RegistryIdentifier> accessibleRecordIds);

    /** Изходящите е-писма (всички, с адрес и статус) — за „Изходящи е-писма" на ADMINISTRATOR.
     * {@code size} се ограничава до 100. */
    NotificationPage findEmails(Optional<NotificationStatus> status, int page, int size);
}
