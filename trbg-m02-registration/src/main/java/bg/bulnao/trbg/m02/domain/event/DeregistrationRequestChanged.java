package bg.bulnao.trbg.m02.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Преход в заявление за заличаване (започнато, подадено, в проверка, указания, оттеглено,
 * отпаднало). Агрегатът е самото заявление, не партидата — публичната история на партидата
 * (М06) не показва производството, докато партидата не бъде заличена (docs/deregistration.md).
 * Самото заличаване се журнализира в М01 като {@code RegistryRecordDeregistered}.
 */
public record DeregistrationRequestChanged(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt,
                                           Actor actor, String eventType) implements DomainEvent {

    public static DeregistrationRequestChanged of(RegistryIdentifier requestId, Actor actor, String eventType) {
        return new DeregistrationRequestChanged(UUID.randomUUID(), requestId, Instant.now(), actor, eventType);
    }
}
