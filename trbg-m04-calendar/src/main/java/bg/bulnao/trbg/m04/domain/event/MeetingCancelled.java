package bg.bulnao.trbg.m04.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Оттегляне на грешно подадена среща в рамките на същия 3-дневен прозорец за
 * корекции по чл. 10, ал. 3 от Наредбата (същият прозорец като
 * {@link MeetingAmended} — заличаването е "пълна корекция", не отделно
 * право). Записът в проекцията се трие (виж {@code MeetingRepository#delete}),
 * но историята остава проследима изцяло през журнала на М12.
 */
public record MeetingCancelled(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                String reason) implements DomainEvent {

    @Override
    public String eventType() {
        return "MeetingCancelled";
    }
}
