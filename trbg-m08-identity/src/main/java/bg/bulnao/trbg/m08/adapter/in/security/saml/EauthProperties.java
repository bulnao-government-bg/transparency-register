package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Конфигурация на реалната SAML2 SSO интеграция с еАвт 2.0 (виж {@code EauthSamlConfig},
 * приложения "e-Avt2.0_Integration_SP_v1.4.docx" + заявлението за присъединяване с издадените
 * OID-та). Режимът е задължителен — без него приложението не стартира, за да не тръгне по невнимание с
 * пробния вход. {@code mode=MOCK} → dev mock адаптерът на {@code IdentityProviderPort}
 * остава единственият вход; {@code mode=SAML} включва паралелно и браузърния SAML2 redirect поток
 * — двете НЕ се изключват взаимно на ниво Spring bean (виж модулния pom.xml).
 *
 * <p>Регистрираният пред ДАЕУ ACS адрес е фиксиран за средата ({@code .../login/saml2/sso/eauth})
 * — затова има само ЕДНА {@code RelyingPartyRegistration} с id {@code "eauth"}, а {@link #environment}
 * избира КОЙ от {@link #test}/{@link #prod} наборите от стойности я захранва, вместо две едновременни
 * регистрации.
 */
@ConfigurationProperties(prefix = "trbg.eauth")
public record EauthProperties(
        Mode mode,
        Environment environment,
        String frontendCallbackUrl,
        String spEntityId,
        EnvironmentConfig test,
        EnvironmentConfig prod) {

    public enum Mode { MOCK, SAML }

    public enum Environment { TEST, PROD }

    /**
     * @param idpMetadataUrl    адрес на метадатата на еАвт IdP (напр.
     *                          {@code https://eauth-test.egov.bg/tfauthbe/saml/metadata/idp}) —
     *                          оттам Spring Security автоматично вади SSO адреса и сертификата на IdP.
     * @param providerOid       OID на системата (нас) съгласно регистъра на ресурсите — от заявлението
     *                          за присъединяване.
     * @param serviceOid        OID на конкретната услуга съгласно регистъра на ресурсите.
     * @param levelOfAssurance  {@code LOW}/{@code SUBSTANTIAL}/{@code HIGH} — заявеното ниво на
     *                          осигуреност в {@code egovbga:RequestedService} разширението.
     * @param signAuthnRequest  подписване на AuthnRequest — опционално в тестова среда (виж SP guide-а),
     *                          задължително в продукция.
     * @param spSigningKeyPath  PEM/PKCS8 частен ключ на SP сертификата (само ако signAuthnRequest=true).
     * @param spSigningCertPath PEM сертификат на SP (само ако signAuthnRequest=true).
     */
    public record EnvironmentConfig(
            String idpMetadataUrl,
            String providerOid,
            String serviceOid,
            String levelOfAssurance,
            boolean signAuthnRequest,
            String spSigningKeyPath,
            String spSigningCertPath) {
    }

    public EauthProperties {
        if (mode == null) {
            throw new IllegalStateException("trbg.eauth.mode не е зададен. Задайте TRBG_EAUTH_MODE=saml (реален вход) "
                    + "или TRBG_EAUTH_MODE=mock (само за разработка — вход с ЕГН без никаква проверка).");
        }
        if (environment == null) {
            environment = Environment.TEST;
        }
        if (frontendCallbackUrl == null || frontendCallbackUrl.isBlank()) {
            frontendCallbackUrl = "http://localhost:5173/account/eauth-callback";
        }
    }

    public boolean samlEnabled() {
        return mode == Mode.SAML;
    }

    /** Активният набор от стойности според {@link #environment} — единствената {@code RelyingPartyRegistration}
     * "eauth" се захранва от него (виж {@code EauthSamlConfig}). */
    public EnvironmentConfig active() {
        return environment == Environment.PROD ? prod : test;
    }
}
