package bg.bulnao.trbg.m11.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record NomenclatureValueDeactivated(UUID eventId, RegistryIdentifier aggregateId,
                                            Instant occurredAt, Actor actor,
                                            NomenclatureType type, String code,
                                            LocalDate validUntil) implements DomainEvent {

    public static NomenclatureValueDeactivated of(NomenclatureValue value, Actor actor) {
        return new NomenclatureValueDeactivated(UUID.randomUUID(), value.id(), Instant.now(),
                actor, value.type(), value.code(), value.validUntil().orElseThrow());
    }

    @Override
    public String eventType() {
        return "NomenclatureValueDeactivated";
    }
}

