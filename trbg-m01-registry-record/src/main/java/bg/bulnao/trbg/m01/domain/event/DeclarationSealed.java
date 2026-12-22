package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Партидата е подпечатана с институционалния електронен печат (временен self-signed
 * сертификат — виж docs/superpowers/specs/2026-08-21-declaration-signing-verification-design.md).
 * Хешът на подпечатания PDF се пази на партидата за сравнение при последващо качване. */
public record DeclarationSealed(UUID eventId, RegistryIdentifier aggregateId,
                                 Instant occurredAt, Actor actor) implements DomainEvent {

    @Override
    public String eventType() {
        return "DeclarationSealed";
    }
}
