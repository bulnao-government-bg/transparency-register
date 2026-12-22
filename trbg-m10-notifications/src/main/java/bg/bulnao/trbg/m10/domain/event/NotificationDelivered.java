package bg.bulnao.trbg.m10.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Резултат от асинхронната доставка на EMAIL ({@code status}: SENT/FAILED) —
 * допълва {@link NotificationSent} (записан като PENDING в транзакцията на операцията).
 * {@code aggregateId} е винаги собственият идентификатор на уведомлението, не партидата:
 * доставките вървят паралелно в отделни нишки и не бива да се състезават за веригата
 * на една и съща партида (виж ponytail бележката в {@code JournalService}).
 */
public record NotificationDelivered(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                    String channel, String status) implements DomainEvent {

    @Override
    public String eventType() {
        return "NotificationDelivered";
    }
}
