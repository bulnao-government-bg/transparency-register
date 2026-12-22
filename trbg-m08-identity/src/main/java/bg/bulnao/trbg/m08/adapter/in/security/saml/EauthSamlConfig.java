package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.saml2.core.Saml2X509Credential;
import org.springframework.security.saml2.provider.service.web.authentication.OpenSaml5AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.web.authentication.Saml2AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.registration.InMemoryRelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;

import java.io.FileReader;
import java.io.IOException;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.X509Certificate;

/**
 * Свързва {@link EauthProperties} и — само при {@code trbg.eauth.mode=saml} — регистрира
 * реалната SAML2 SP интеграция с еАвт 2.0. И двата beans тук докосват мрежата
 * ({@link RelyingPartyRegistrations#fromMetadataLocation} тегли IdP метадатата по HTTP при
 * стартиране), затова са изрично условни — dev/mock деплойментите не правят нито един network
 * call заради тях.
 *
 * <p>ACS адресът е фиксиран от регистрацията пред ДАЕУ ({@code .../login/saml2/sso/eauth}) за
 * двете среди (само hostname-ът се различава) — затова е точно ЕДНА {@code RelyingPartyRegistration}
 * с id {@code "eauth"}, захранена от {@link EauthProperties#active()} според
 * {@code trbg.eauth.environment}, не по две едновременни регистрации.
 */
@Configuration
@EnableConfigurationProperties(EauthProperties.class)
public class EauthSamlConfig {

    @Bean
    @ConditionalOnExpression("'${trbg.eauth.mode:mock}'.equalsIgnoreCase('saml')")
    RelyingPartyRegistrationRepository eauthRelyingPartyRegistrationRepository(EauthProperties props) {
        EauthProperties.EnvironmentConfig env = props.active();
        if (env.idpMetadataUrl() == null || env.idpMetadataUrl().isBlank()) {
            throw new IllegalStateException("trbg.eauth.mode=saml (среда " + props.environment()
                    + "), но липсва IdP metadata URL — задайте TRBG_EAUTH_" + props.environment()
                    + "_IDP_METADATA_URL.");
        }
        RelyingPartyRegistration.Builder builder = RelyingPartyRegistrations
                .fromMetadataLocation(env.idpMetadataUrl())
                .registrationId("eauth")
                .assertionConsumerServiceLocation("{baseUrl}/login/saml2/sso/{registrationId}");
        if (props.spEntityId() != null && !props.spEntityId().isBlank()) {
            builder.entityId(props.spEntityId());
        }
        if (env.signAuthnRequest()) {
            Saml2X509Credential signingCredential = loadSigningCredential(env);
            builder.signingX509Credentials(credentials -> credentials.add(signingCredential));
        }
        return new InMemoryRelyingPartyRegistrationRepository(builder.build());
    }

    @Bean
    @ConditionalOnExpression("'${trbg.eauth.mode:mock}'.equalsIgnoreCase('saml')")
    Saml2AuthenticationRequestResolver eauthAuthenticationRequestResolver(
            RelyingPartyRegistrationRepository registrations, EauthProperties props) {
        var resolver = new OpenSaml5AuthenticationRequestResolver(registrations);
        resolver.setAuthnRequestCustomizer(new EauthAuthnRequestExtensionCustomizer(props.active()));
        return resolver;
    }

    /** Само за продукция ({@code sign-authn-request=true}) — тестовата среда изрично допуска
     * неподписан AuthnRequest (виж SP guide-a). Ползва BouncyCastle (вече зависимост на модула
     * за PAdES проверката на КЕП) за PEM parsing — JDK-то няма вградено API за това. */
    private static Saml2X509Credential loadSigningCredential(EauthProperties.EnvironmentConfig env) {
        if (env.spSigningKeyPath() == null || env.spSigningKeyPath().isBlank()
                || env.spSigningCertPath() == null || env.spSigningCertPath().isBlank()) {
            throw new IllegalStateException(
                    "trbg.eauth.*.sign-authn-request=true, но липсва SP сертификат/ключ за подписване "
                    + "(sp-signing-key-path/sp-signing-cert-path).");
        }
        Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
        try {
            PrivateKey privateKey = readPrivateKey(env.spSigningKeyPath());
            X509Certificate certificate = readCertificate(env.spSigningCertPath());
            return new Saml2X509Credential(privateKey, certificate, Saml2X509Credential.Saml2X509CredentialType.SIGNING);
        } catch (IOException | java.security.cert.CertificateException e) {
            throw new IllegalStateException("Не може да се зареди SP сертификатът за подписване на AuthnRequest ("
                    + env.spSigningKeyPath() + " / " + env.spSigningCertPath() + ").", e);
        }
    }

    static PrivateKey readPrivateKey(String path) throws IOException {
        try (PEMParser parser = new PEMParser(new FileReader(path))) {
            Object parsed = parser.readObject();
            JcaPEMKeyConverter converter = new JcaPEMKeyConverter().setProvider("BC");
            if (parsed instanceof PEMKeyPair pemKeyPair) { // PKCS#1: BEGIN RSA PRIVATE KEY
                return converter.getKeyPair(pemKeyPair).getPrivate();
            }
            if (parsed instanceof PrivateKeyInfo info) { // PKCS#8: BEGIN PRIVATE KEY
                return converter.getPrivateKey(info);
            }
            throw new IOException("Неразпознат формат на частния ключ: " + path);
        }
    }

    private static X509Certificate readCertificate(String path) throws IOException, java.security.cert.CertificateException {
        try (PEMParser parser = new PEMParser(new FileReader(path))) {
            Object parsed = parser.readObject();
            if (parsed instanceof X509CertificateHolder certificateHolder) {
                return new JcaX509CertificateConverter().setProvider("BC").getCertificate(certificateHolder);
            }
            throw new IOException("Неразпознат формат на сертификата: " + path);
        }
    }
}
