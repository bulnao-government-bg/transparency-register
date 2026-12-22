package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Промяна във вписаните обстоятелства (чл. 5, ал. 8 от Наредбата — 7-дневен срок). */
public record ParticularsChanged(UUID eventId, RegistryIdentifier aggregateId,
                                  Instant occurredAt, Actor actor) implements DomainEvent {

    @Override
    public String eventType() {
        return "ParticularsChanged";
    }
}
