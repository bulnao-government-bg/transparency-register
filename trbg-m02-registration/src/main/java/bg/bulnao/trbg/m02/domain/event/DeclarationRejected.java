package bg.bulnao.trbg.m02.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Отхвърлена декларация — невалиден КЕП. Партидата остава в предишния си статус. */
public record DeclarationRejected(UUID eventId, RegistryIdentifier aggregateId,
                                   Instant occurredAt, Actor actor,
                                   RegistryIdentifier registryRecordId, String reason) implements DomainEvent {

    @Override
    public String eventType() {
        return "DeclarationRejected";
    }
}
