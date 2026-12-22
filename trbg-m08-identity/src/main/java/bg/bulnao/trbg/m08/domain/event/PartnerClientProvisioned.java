package bg.bulnao.trbg.m08.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Създаден партньорски API клиент за институция по чл. 5 — не носи тайната, само факта. */
public record PartnerClientProvisioned(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "PartnerClientProvisioned";
    }
}
