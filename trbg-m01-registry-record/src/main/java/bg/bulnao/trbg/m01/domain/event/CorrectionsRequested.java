package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** "указания за отстраняване на нередовности" (чл. 7, ал. 2 от Наредбата). */
public record CorrectionsRequested(UUID eventId, RegistryIdentifier aggregateId,
                                    Instant occurredAt, Actor actor, String instructions) implements DomainEvent {

    @Override
    public String eventType() {
        return "CorrectionsRequested";
    }
}
