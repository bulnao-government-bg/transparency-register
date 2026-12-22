package bg.bulnao.trbg.m01.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Изтегляне на списъка с представители по орган по чл. 5 (чл. 17, ал. 1, т. 1–2 ЗППИ).
 * Изнасят се лични данни (е-пощи), затова всяко изтегляне се журналира. Агрегатът е акаунтът
 * на изтеглилия, т.е. веригата в М12 е по потребител. */
public record InstitutionRepresentativesExported(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt,
                                                 Actor actor, String authorityBodyCode, int recordCount)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "InstitutionRepresentativesExported";
    }
}
