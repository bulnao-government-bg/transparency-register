package bg.bulnao.trbg.m10.port.out;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationPage;
import bg.bulnao.trbg.m10.domain.NotificationStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface NotificationRepository {

    void save(Notification notification);

    Optional<Notification> findById(RegistryIdentifier id);

    List<Notification> findByRegistryRecordId(RegistryIdentifier registryRecordId);

    List<Notification> findInboxByRegistryRecordIds(List<RegistryIdentifier> registryRecordIds);

    List<Notification> findByRole(Actor.Role role);

    /** Известия без изрична цел (нито партида, нито роля) в канал INTERNAL_INBOX — видими за
     * всеки логнат потребител. EMAIL без цел са лични и не се връщат. */
    List<Notification> findWithoutTarget();

    /** Брой непрочетени за баджа: известия без цел + по роля + по подадените партиди, минус
     * вече прочетените от {@code accountId}. Смята се със {@code count(*)} заявки, не чрез
     * зареждане на списъци. */
    long countUnreadForInbox(UUID accountId, Actor.Role role, List<RegistryIdentifier> accessibleRecordIds);

    void markRead(RegistryIdentifier notificationId, UUID accountId);

    Set<RegistryIdentifier> findReadNotificationIds(UUID accountId, List<RegistryIdentifier> notificationIds);

    /** Канал EMAIL, най-новите първи, по желание само с даден статус. */
    NotificationPage findEmails(Optional<NotificationStatus> status, int page, int size);
}
