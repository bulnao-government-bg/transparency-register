package bg.bulnao.trbg.m10.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.Optional;

/**
 * Пълен запис на изпратено (или неуспешно опитано) съобщение — канал,
 * съдържание, момент и резултат (раздел 4.10 от архитектурния документ).
 * Не е командван агрегат — веднъж създадено, съобщение не се променя, освен статуса на
 * доставката на EMAIL (PENDING → SENT/FAILED, виж {@link #withDeliveryResult}).
 *
 * <p>{@code target} е {@link Optional#empty()} само за извънредни известия без определен
 * получател (напр. пряко изпратени по адрес чрез {@link bg.bulnao.trbg.m10.port.in.SendNotification},
 * без обвързване към партида/роля) — обичайният случай носи точно един от двата варианта
 * на {@link NotificationTarget}.
 */
public record Notification(RegistryIdentifier id, Optional<NotificationTarget> target,
                            NotificationChannel channel, Optional<String> recipientAddress,
                            Optional<String> templateCode, String subject, String body, Instant sentAt,
                            NotificationStatus status, Optional<String> failureReason) {

    public Notification withDeliveryResult(NotificationStatus newStatus, Optional<String> newFailureReason) {
        return new Notification(id, target, channel, recipientAddress, templateCode, subject, body, sentAt,
                newStatus, newFailureReason);
    }

    /** Удобство за съществуващите read пътища, обвързани конкретно с партида. */
    public Optional<RegistryIdentifier> registryRecordId() {
        return target.filter(t -> t instanceof NotificationTarget.ForRegistryRecord)
                .map(t -> ((NotificationTarget.ForRegistryRecord) t).registryRecordId());
    }
}
