package bg.bulnao.trbg.m10.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Записано съобщение — журнализира се независимо от резултата ({@code status}:
 * SENT/FAILED, или PENDING за EMAIL — резултатът от доставката идва после като
 * {@link NotificationDelivered}), за пълна проследимост на комуникацията.
 * {@code aggregateId} е партидата, за която се отнася уведомлението (ако има
 * такава) — за общи/масови известия ползва собствения идентификатор на
 * уведомлението, тъй като журналът изисква ненулев aggregateId.
 */
public record NotificationSent(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                String channel, String status) implements DomainEvent {

    @Override
    public String eventType() {
        return "NotificationSent";
    }
}
