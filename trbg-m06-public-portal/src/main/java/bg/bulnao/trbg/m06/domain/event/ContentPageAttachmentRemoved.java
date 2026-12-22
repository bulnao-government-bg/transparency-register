package bg.bulnao.trbg.m06.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Изтрит прикачен файл от информационна страница (журнализира се, чл. 12, ал. 3 НОИИСРЕАУ). */
public record ContentPageAttachmentRemoved(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt,
                                            Actor actor, String slug, UUID attachmentId, String fileName)
        implements DomainEvent {

    public static ContentPageAttachmentRemoved of(String slug, UUID attachmentId, String fileName, Actor actor) {
        UUID aggregate = UUID.nameUUIDFromBytes(("content-page:" + slug).getBytes(StandardCharsets.UTF_8));
        return new ContentPageAttachmentRemoved(UUID.randomUUID(), RegistryIdentifier.of(aggregate),
                Instant.now(), actor, slug, attachmentId, fileName);
    }

    @Override
    public String eventType() {
        return "ContentPageAttachmentRemoved";
    }
}
