package bg.bulnao.trbg.m10.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/**
 * Нова версия на шаблон за съобщение. {@code aggregateId} е синтетичен
 * (детерминиран от кода на шаблона), тъй като шаблоните не са партиди на М01 —
 * журналът изисква ненулев aggregateId за всяко събитие.
 */
public record TemplateUpdated(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                               String templateCode, int version) implements DomainEvent {

    @Override
    public String eventType() {
        return "TemplateUpdated";
    }
}
