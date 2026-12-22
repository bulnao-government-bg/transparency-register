package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * "заличаване на заявените данни" — автоматично при неизпълнение на указанията
 * в срок (чл. 7, ал. 3 от Наредбата).
 */
public record SubmissionDataDeleted(UUID eventId, RegistryIdentifier aggregateId,
                                     Instant occurredAt, Actor actor, String reason) implements DomainEvent {

    @Override
    public String eventType() {
        return "SubmissionDataDeleted";
    }
}
