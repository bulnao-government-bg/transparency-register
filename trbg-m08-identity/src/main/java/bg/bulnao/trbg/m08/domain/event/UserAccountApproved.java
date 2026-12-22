package bg.bulnao.trbg.m08.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Одобрена заявка за роля, изискваща одобрение (в момента само INSTITUTION_ADMIN). */
public record UserAccountApproved(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "UserAccountApproved";
    }
}
