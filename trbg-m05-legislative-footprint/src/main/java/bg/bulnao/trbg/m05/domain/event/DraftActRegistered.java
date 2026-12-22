package bg.bulnao.trbg.m05.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Регистриране на проект на акт в Системата (чл. 11, ал. 1 от Наредбата). */
public record DraftActRegistered(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                  String actType, String identifier, String publicationUrl,
                                  String registeredByAuthorityBodyCode) implements DomainEvent {

    @Override
    public String eventType() {
        return "DraftActRegistered";
    }
}
