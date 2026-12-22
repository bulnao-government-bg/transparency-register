package bg.bulnao.trbg.m10.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface NotificationReadJpaRepository extends JpaRepository<NotificationReadEntity, NotificationReadEntity.Key> {

    List<NotificationReadEntity> findByAccountIdAndNotificationIdIn(UUID accountId, List<UUID> notificationIds);
}
