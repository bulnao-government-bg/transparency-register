package bg.bulnao.trbg.m05.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Служебно разкачване на среща от проект на акт (корекция на грешно свързване по чл. 11) —
 * обратното на {@link MeetingLinkedToDraftAct}.
 */
public record MeetingUnlinkedFromDraftAct(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt,
                                           Actor actor, String meetingNumber) implements DomainEvent {

    @Override
    public String eventType() {
        return "MeetingUnlinkedFromDraftAct";
    }
}
