package bg.bulnao.trbg.m04.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Вписване на среща с присвоен уникален регистрационен номер (чл. 10, ал. 2 от
 * Наредбата). Моментът на това събитие е началото на 3-дневния прозорец за
 * корекции по чл. 10, ал. 3 — извежда се от журнала на М12, не от отделно поле.
 */
public record MeetingRegistered(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                 String meetingNumber) implements DomainEvent {

    @Override
    public String eventType() {
        return "MeetingRegistered";
    }
}
