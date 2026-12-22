package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;

import java.time.Instant;
import java.util.UUID;

/** "вписване" (чл. 7, ал. 4 от Наредбата) — партидата е вписана и публикувана. */
public record RegistryRecordRegistered(UUID eventId, RegistryIdentifier aggregateId,
                                        Instant occurredAt, Actor actor,
                                        RegistrationNumber registrationNumber) implements DomainEvent {

    @Override
    public String eventType() {
        return "RegistryRecordRegistered";
    }
}
