package bg.bulnao.trbg.m06.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Редакция на информационна страница през back-office (чл. 12, ал. 3 НОИИСРЕАУ —
 * промяната се журнализира). {@code aggregateId} е детерминиран по slug, за да
 * се верижат последователните редакции на една и съща страница в журнала на М12.
 */
public record ContentPageEdited(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                 String slug) implements DomainEvent {

    public static ContentPageEdited of(String slug, Actor actor) {
        UUID aggregate = UUID.nameUUIDFromBytes(("content-page:" + slug).getBytes(StandardCharsets.UTF_8));
        return new ContentPageEdited(UUID.randomUUID(), RegistryIdentifier.of(aggregate),
                Instant.now(), actor, slug);
    }

    @Override
    public String eventType() {
        return "ContentPageEdited";
    }
}
