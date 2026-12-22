package bg.bulnao.trbg.m11.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

public record NomenclatureValueAdded(UUID eventId, RegistryIdentifier aggregateId,
                                      Instant occurredAt, Actor actor,
                                      NomenclatureType type, String code) implements DomainEvent {

    public static NomenclatureValueAdded of(NomenclatureValue value, Actor actor) {
        return new NomenclatureValueAdded(UUID.randomUUID(), value.id(), Instant.now(),
                actor, value.type(), value.code());
    }

    @Override
    public String eventType() {
        return "NomenclatureValueAdded";
    }
}
