package bg.bulnao.trbg.m06.domain.event;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.UUID;

/** Издаване на удостоверение за вписани обстоятелства (чл. 1, ал. 1, т. 1 от Наредбата). */
public record CertificateIssued(UUID eventId, RegistryIdentifier aggregateId, Instant occurredAt, Actor actor,
                                 UUID verificationCode) implements DomainEvent {

    @Override
    public String eventType() {
        return "CertificateIssued";
    }
}
