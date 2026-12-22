package bg.bulnao.trbg.m06.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Качен прикачен файл към информационна страница (журнализира се, чл. 12, ал. 3
 * НОИИСРЕАУ). {@code aggregateId} е детерминиран по slug — верижи се с
 * {@link ContentPageEdited} и {@link ContentPageAttachmentRemoved} за същата страница.
 */
public record ContentPageAttachmentAdded(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt,
                                          Actor actor, String slug, UUID attachmentId, String fileName)
        implements DomainEvent {

    public static ContentPageAttachmentAdded of(String slug, UUID attachmentId, String fileName, Actor actor) {
        UUID aggregate = UUID.nameUUIDFromBytes(("content-page:" + slug).getBytes(StandardCharsets.UTF_8));
        return new ContentPageAttachmentAdded(UUID.randomUUID(), RegistryIdentifier.of(aggregate),
                Instant.now(), actor, slug, attachmentId, fileName);
    }

    @Override
    public String eventType() {
        return "ContentPageAttachmentAdded";
    }
}
