package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.DraftActReference;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Добавяне на нови проекти на актове по чл. 3, ал. 1 ЗППИ към вече вписана партида
 * (self-service, извън първоначалната регистрация) — вижте бележката в
 * {@link bg.bulnao.trbg.m01.domain.DraftActReference} за разграничението от М05.
 */
public record DraftActsAdded(UUID eventId, RegistryIdentifier aggregateId,
                              Instant occurredAt, Actor actor, List<DraftActReference> addedDraftActs)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "DraftActsAdded";
    }
}
