package bg.bulnao.trbg.m10.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.IdClass;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Per-акаунт read state — известието само по себе си не принадлежи на един акаунт (виж
 * {@code NotificationTarget} javadoc), затова "прочетено" живее тук, не в notification. */
@Entity
@Table(name = "notification_read")
@IdClass(NotificationReadEntity.Key.class)
public class NotificationReadEntity {

    @Id
    @Column(name = "notification_id", updatable = false)
    private UUID notificationId;

    @Id
    @Column(name = "account_id", updatable = false)
    private UUID accountId;

    @Column(name = "read_at", nullable = false, updatable = false)
    private Instant readAt;

    protected NotificationReadEntity() {
    }

    public NotificationReadEntity(UUID notificationId, UUID accountId, Instant readAt) {
        this.notificationId = notificationId;
        this.accountId = accountId;
        this.readAt = readAt;
    }

    public UUID getNotificationId() { return notificationId; }
    public UUID getAccountId() { return accountId; }
    public Instant getReadAt() { return readAt; }

    public static final class Key implements Serializable {
        private UUID notificationId;
        private UUID accountId;

        public Key() {
        }

        public Key(UUID notificationId, UUID accountId) {
            this.notificationId = notificationId;
            this.accountId = accountId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(notificationId, key.notificationId) && Objects.equals(accountId, key.accountId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(notificationId, accountId);
        }
    }
}
