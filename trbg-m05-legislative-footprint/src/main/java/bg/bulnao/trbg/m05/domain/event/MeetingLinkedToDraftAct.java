package bg.bulnao.trbg.m05.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Отбелязване, че темата на дадена среща е станала част от съдържанието на
 * публикувания проект на акт (чл. 11, ал. 1-2 от Наредбата).
 */
public record MeetingLinkedToDraftAct(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                       String meetingNumber) implements DomainEvent {

    @Override
    public String eventType() {
        return "MeetingLinkedToDraftAct";
    }
}
