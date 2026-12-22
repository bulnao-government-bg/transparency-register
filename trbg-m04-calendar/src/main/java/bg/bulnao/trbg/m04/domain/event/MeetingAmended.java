package bg.bulnao.trbg.m04.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Промяна в подадената информация в рамките на 3-дневния прозорец за
 * корекции (чл. 10, ал. 3 от Наредбата). След изтичане на прозореца
 * приложният слой отказва нови такива събития — историята остава проследима
 * изцяло през журнала на М12.
 */
public record MeetingAmended(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "MeetingAmended";
    }
}
