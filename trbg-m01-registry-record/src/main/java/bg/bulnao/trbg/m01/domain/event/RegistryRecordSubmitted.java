package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.EntryType;

import java.time.Instant;
import java.util.UUID;

/** "заявяване" (чл. 7, ал. 4 от Наредбата) — начално подаване на партида. */
public record RegistryRecordSubmitted(UUID eventId, RegistryIdentifier aggregateId,
                                       Instant occurredAt, Actor actor,
                                       EntryType entryType) implements DomainEvent {

    @Override
    public String eventType() {
        return "RegistryRecordSubmitted";
    }
}
