package bg.bulnao.trbg.m08.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Служебна деактивация на акаунт от ADMINISTRATOR. */
public record UserAccountDeactivated(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "UserAccountDeactivated";
    }
}
