package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.metadata.SPSSODescriptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.saml2.core.Saml2X509Credential;
import org.springframework.security.saml2.provider.service.metadata.OpenSaml5MetadataResolver;
import org.springframework.security.saml2.provider.service.metadata.RequestMatcherMetadataResponseResolver;
import org.springframework.security.saml2.provider.service.metadata.Saml2MetadataResponseResolver;
import org.springframework.security.saml2.provider.service.web.authentication.OpenSaml5AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.web.authentication.Saml2AuthenticationRequestResolver;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrations;

import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLConnection;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.X509Certificate;

/**
 * Свързва {@link EauthProperties} и — само при {@code trbg.eauth.mode=saml} — регистрира
 * реалната SAML2 SP интеграция с еАвт 2.0. Метадатата на IdP се тегли по HTTP (виж
 * {@link EauthRegistrationRepository}), затова beans-ите са изрично условни — dev/mock деплойментите не правят нито един network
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
        // Извън зареждането: грешна настройка на ключа спира старта, недостъпна еАвт — не.
        Saml2X509Credential signingCredential = env.signAuthnRequest() ? loadSigningCredential(env) : null;
        return new EauthRegistrationRepository(() -> registration(props, signingCredential));
    }

    private static RelyingPartyRegistration registration(EauthProperties props, Saml2X509Credential signingCredential) {
        RelyingPartyRegistration.Builder builder = metadata(props.active().idpMetadataUrl())
                .registrationId("eauth")
                .assertionConsumerServiceLocation("{baseUrl}/login/saml2/sso/{registrationId}");
        if (props.spEntityId() != null && !props.spEntityId().isBlank()) {
            builder.entityId(props.spEntityId());
        }
        if (signingCredential != null) {
            builder.signingX509Credentials(credentials -> credentials.add(signingCredential));
            // Продукционната еАвт криптира assertion-а със сертификата от нашата метадата; без него спира с
            // "Key encryption credential and contained key are required". Същият ключ, както при другите системи.
            builder.decryptionX509Credentials(credentials -> credentials.add(Saml2X509Credential.decryption(
                    signingCredential.getPrivateKey(), signingCredential.getCertificate())));
            // Само с ключа Spring подписва единствено ако метадатата на IdP носи WantAuthnRequestsSigned.
            builder.authnRequestsSigned(true);
        }
        return builder.build();
    }

    /** Не {@code fromMetadataLocation}: то няма таймаут и замлъкнал сървър би спрял старта и планираните задачи. */
    private static RelyingPartyRegistration.Builder metadata(String location) {
        try {
            URLConnection connection = URI.create(location).toURL().openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            try (InputStream in = connection.getInputStream()) {
                return RelyingPartyRegistrations.fromMetadata(in);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** SP метадатата, която чете еАвт. {@code .saml2Metadata()} в SecurityConfig взима този bean автоматично. */
    @Bean
    @ConditionalOnExpression("'${trbg.eauth.mode:mock}'.equalsIgnoreCase('saml')")
    Saml2MetadataResponseResolver eauthMetadataResponseResolver(RelyingPartyRegistrationRepository registrations) {
        var metadata = new OpenSaml5MetadataResolver();
        metadata.setEntityDescriptorCustomizer(parameters -> {
            if (!parameters.getRelyingPartyRegistration().getSigningX509Credentials().isEmpty()) {
                SPSSODescriptor sp = parameters.getEntityDescriptor().getSPSSODescriptor(SAMLConstants.SAML20P_NS);
                sp.setAuthnRequestsSigned(true);
                sp.setWantAssertionsSigned(true);
            }
        });
        return new RequestMatcherMetadataResponseResolver(registrations, metadata);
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
