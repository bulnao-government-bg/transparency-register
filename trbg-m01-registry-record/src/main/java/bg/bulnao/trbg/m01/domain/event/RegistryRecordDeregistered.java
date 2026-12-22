package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.DeregistrationType;

import java.time.Instant;
import java.util.UUID;

/** "заличаване на вписването" — по заявление или служебно (чл. 8 от Наредбата). */
public record RegistryRecordDeregistered(UUID eventId, RegistryIdentifier aggregateId,
                                          Instant occurredAt, Actor actor,
                                          DeregistrationType deregistrationType, String reason) implements DomainEvent {

    @Override
    public String eventType() {
        return "RegistryRecordDeregistered";
    }
}
