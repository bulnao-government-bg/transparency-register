package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.AuthenticatedIdentity;

/**
 * Изходен порт към дев-mock симулацията на електронна идентификация (eAuth на ДАЕУ —
 * чл. 5, ал. 2, т. 1–3 ЗЕУ) — приема токен, връща доказан идентификатор синхронно.
 *
 * <p><b>Реалният еАвт 2.0 е SAML 2.0 Web Browser SSO (HTTP-POST binding), НЕ OpenID Connect</b> —
 * браузърен redirect/POST поток, не заявка-отговор с токен, затова НЕ се вписва в тази
 * абстракция и не се имплементира като {@link IdentityProviderPort} адаптер. Реалната интеграция
 * е окабелена паралелно през Spring Security ({@code .saml2Login()}, виж
 * {@code EauthSamlConfig}/{@code EauthSamlAuthenticationSuccessHandler} в
 * {@code adapter.in.security.saml}), активна при {@code trbg.eauth.mode=saml}. Този порт остава
 * само за dev mock пътя ({@code trbg.eauth.mode=mock}, по подразбиране).
 */
public interface IdentityProviderPort {

    /**
     * @param credentialToken токен/удостоверение от идентификационното средство
     * @throws DomainException ако идентификацията е неуспешна
     */
    AuthenticatedIdentity authenticate(String credentialToken);
}
