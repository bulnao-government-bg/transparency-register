package bg.bulnao.trbg.m08.domain;

import java.util.Objects;

/**
 * Самоличност, доказана от еАвт (подписан SAML отговор) — идентификаторът е ГОЛОТО ЕГН (без ETSI
 * префикса), {@code eauthName} е {@code personName} от същия assertion (може да е празно). Идва само от
 * сървъра; клиентът никога не я подава, при регистрация тя се взима от signup ticket-а.
 */
public record VerifiedIdentity(String personIdentifier, String eauthName) {

    public VerifiedIdentity {
        Objects.requireNonNull(personIdentifier, "personIdentifier");
    }
}
