package bg.bulnao.trbg.m02.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Приета декларация с валиден КЕП — партидата преминава в "вписване" (чл. 6, ал. 3 от Наредбата). */
public record DeclarationSubmitted(UUID eventId, RegistryIdentifier aggregateId,
                                    Instant occurredAt, Actor actor,
                                    RegistryIdentifier registryRecordId) implements DomainEvent {

    @Override
    public String eventType() {
        return "DeclarationSubmitted";
    }
}
