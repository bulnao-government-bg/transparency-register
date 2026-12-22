package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** "в процес на проверка" — вписване чрез упълномощено лице (чл. 7, ал. 1 от Наредбата). */
public record RegistrationUnderReview(UUID eventId, RegistryIdentifier aggregateId,
                                       Instant occurredAt, Actor actor) implements DomainEvent {

    @Override
    public String eventType() {
        return "RegistrationUnderReview";
    }
}
