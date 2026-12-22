package bg.bulnao.trbg.m08.domain;

import java.util.Objects;

/**
 * Резултат от успешна електронна идентификация — само доказаният идентификатор
 * на лицето (ЕГН/ЛНЧ) и нивото на осигуреност. Ролята НЕ идва от eAuth (то не
 * знае нищо за приложната роля в системата) — при вход се извежда от вече
 * съществуваща {@link UserAccount} по {@code personIdentifier}, при регистрация
 * се избира от потребителя (виж {@code AuthController}).
 */
public record AuthenticatedIdentity(String personIdentifier, AssuranceLevel assuranceLevel) {

    public AuthenticatedIdentity {
        Objects.requireNonNull(personIdentifier, "personIdentifier");
        Objects.requireNonNull(assuranceLevel, "assuranceLevel");
    }
}
