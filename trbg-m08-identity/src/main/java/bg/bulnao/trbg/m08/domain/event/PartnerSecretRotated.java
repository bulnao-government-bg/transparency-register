package bg.bulnao.trbg.m08.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Ротирана тайна на партньорски API клиент — не носи тайната, само факта и момента. */
public record PartnerSecretRotated(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "PartnerSecretRotated";
    }
}
