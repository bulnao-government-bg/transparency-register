package bg.bulnao.trbg.m08.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Служебна редакция на имена/роля/институция от ADMINISTRATOR (виж
 * {@code UserAdminController#update}) — новите стойности се журнализират в payload-а. */
public record UserAccountEdited(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "UserAccountEdited";
    }
}
