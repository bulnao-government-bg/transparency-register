package bg.bulnao.trbg.m08.adapter.in.security;

import bg.bulnao.trbg.kernel.Actor;

import java.util.Objects;

/**
 * Spring Security principal за автентикирана партньорска (client-credentials) заявка
 * към {@code /api/v1/partner/**}. Носи органа по чл. 5, който партньорският клиент
 * представлява — взима се от токена, НИКОГА от request body.
 */
public record PartnerPrincipal(String clientId, String authorityBodyCode) {

    public PartnerPrincipal {
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(authorityBodyCode, "authorityBodyCode");
    }

    /** Извършителят за журнала — институцията, не физическо лице. */
    public Actor.InstitutionSystem actor(String operatorReference) {
        return new Actor.InstitutionSystem(authorityBodyCode, operatorReference);
    }
}
