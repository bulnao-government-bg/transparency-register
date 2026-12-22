package bg.bulnao.trbg.m02.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Запечатана декларация за конкретен подписващ (преди подписване с КЕП). */
public record DeclarationSealed(UUID eventId, RegistryIdentifier aggregateId,
                                Instant occurredAt, Actor actor,
                                RegistryIdentifier registryRecordId, String signerIdentifier,
                                String hash) implements DomainEvent {

    @Override
    public String eventType() {
        return "DeclarationSealed";
    }
}
