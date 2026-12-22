package bg.bulnao.trbg.m09.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m09.domain.RegistrySource;

import java.time.Instant;
import java.util.UUID;

/**
 * Журнален отпечатък на всяка насрещна справка към първичен регистър (чл. 12,
 * ал. 2 ЗППИ — целият обмен се журнализира). {@code aggregateId} е партидата
 * на М01, по повод на която е направена справката (корелация, не собственик).
 */
public record ExternalRegistryQueried(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                       RegistrySource source, String queryKey, String outcome) implements DomainEvent {

    @Override
    public String eventType() {
        return "ExternalRegistryQueried";
    }
}
