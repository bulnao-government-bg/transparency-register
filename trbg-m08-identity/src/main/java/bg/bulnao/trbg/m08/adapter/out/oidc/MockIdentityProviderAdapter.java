package bg.bulnao.trbg.m08.adapter.out.oidc;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.AssuranceLevel;
import bg.bulnao.trbg.m08.domain.AuthenticatedIdentity;
import bg.bulnao.trbg.m08.port.out.IdentityProviderPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Dev/тестова заглушка на eAuth. НЕ Е сигурна за производствена употреба —
 * приема токена директно като ЕГН/ЛНЧ на лицето (симулира резултата от
 * "подписването"), без реална проверка. Активна при {@code trbg.eauth.mode=mock}
 * (по подразбиране) — реалната SAML2 интеграция (виж
 * {@code bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlConfig}, {@code trbg.eauth.mode=saml})
 * е паралелен браузърен поток, не имплементация на {@link bg.bulnao.trbg.m08.port.out.IdentityProviderPort}
 * (виж javadoc-а там защо).
 */
@Component
// Само при trbg.eauth.mode=mock (по подразбиране). При saml този bean НЕ съществува — иначе JSON ендпойнтът
// /eauth/login би приел произволно ЕГН като „самоличност" и би издал JWT без никаква проверка (виж AuthController).
@ConditionalOnProperty(name = "trbg.eauth.mode", havingValue = "mock", matchIfMissing = true)
public class MockIdentityProviderAdapter implements IdentityProviderPort {

    @Override
    public AuthenticatedIdentity authenticate(String credentialToken) {
        if (credentialToken == null || credentialToken.isBlank()) {
            throw new DomainException("Празен токен за идентификация (dev mock)");
        }
        return new AuthenticatedIdentity(credentialToken, AssuranceLevel.HIGH);
    }
}
