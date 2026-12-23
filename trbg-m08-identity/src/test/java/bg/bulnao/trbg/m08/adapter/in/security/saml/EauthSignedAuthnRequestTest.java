package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class EauthSignedAuthnRequestTest {

    @TempDir
    Path dir;

    /** Метадатата на IdP тук НЕ съдържа WantAuthnRequestsSigned — sign-authn-request=true трябва да стига. */
    @Test
    void signs_even_when_the_idp_metadata_does_not_ask_for_it() throws Exception {
        assertThat(authnRequestXml(true)).contains("SignatureValue");
        assertThat(authnRequestXml(false)).contains("AuthnRequest").doesNotContain("SignatureValue");
    }

    @Test
    void unreachable_metadata_does_not_stop_the_start_and_is_retried() throws Exception {
        Path metadata = dir.resolve("late.xml");
        var env = new EauthProperties.EnvironmentConfig(metadata.toUri().toString(), "1.2.3", "1.2.3.4",
                "SUBSTANTIAL", false, null, null);
        var props = new EauthProperties(EauthProperties.Mode.SAML, EauthProperties.Environment.PROD, null,
                "https://sp.example", null, env);
        var repository = (EauthRegistrationRepository) new EauthSamlConfig().eauthRelyingPartyRegistrationRepository(props);
        assertThat(repository.findByRegistrationId("eauth")).isNull();

        authnRequestXml(false); // записва валидна idp.xml
        Files.copy(dir.resolve("idp.xml"), metadata);
        Instant now = Instant.now();
        repository.refresh(now);
        assertThat(repository.findByRegistrationId("eauth")).isNotNull();
        assertThat(repository.findByRegistrationId("друга")).isNull();

        var loaded = repository.findByRegistrationId("eauth");
        Files.writeString(metadata, "<html>поддръжка</html>");
        repository.refresh(now.plus(EauthRegistrationRepository.REFRESH).plusSeconds(1));
        assertThat(repository.findByRegistrationId("eauth")).isSameAs(loaded); // остава последната добра
    }

    private String authnRequestXml(boolean sign) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        X500Name name = new X500Name("CN=test");
        Instant now = Instant.now();
        byte[] certificate = new JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date.from(now),
                Date.from(now.plus(Duration.ofDays(1))), name, pair.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate())).getEncoded();
        Path key = pem("sp.key", "PRIVATE KEY", pair.getPrivate().getEncoded());
        Path cert = pem("sp.crt", "CERTIFICATE", certificate);
        Path metadata = Files.writeString(dir.resolve("idp.xml"), """
                <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata" entityID="https://idp.example">
                <md:IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                <md:KeyDescriptor use="signing"><ds:KeyInfo xmlns:ds="http://www.w3.org/2000/09/xmldsig#"><ds:X509Data>
                <ds:X509Certificate>%s</ds:X509Certificate></ds:X509Data></ds:KeyInfo></md:KeyDescriptor>
                <md:SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                 Location="https://idp.example/sso"/></md:IDPSSODescriptor></md:EntityDescriptor>
                """.formatted(Base64.getEncoder().encodeToString(certificate)));
        var env = new EauthProperties.EnvironmentConfig(metadata.toUri().toString(), "1.2.3", "1.2.3.4",
                "SUBSTANTIAL", sign, key.toString(), cert.toString());
        var props = new EauthProperties(EauthProperties.Mode.SAML, EauthProperties.Environment.PROD, null,
                "https://sp.example", null, env);

        EauthSamlConfig config = new EauthSamlConfig();
        var resolver = config.eauthAuthenticationRequestResolver(
                config.eauthRelyingPartyRegistrationRepository(props), props);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/saml2/authenticate/eauth");
        request.setServletPath("/saml2/authenticate/eauth");
        AbstractSaml2AuthenticationRequest authnRequest = resolver.resolve(request);
        return new String(Base64.getMimeDecoder().decode(authnRequest.getSamlRequest()), StandardCharsets.UTF_8);
    }

    private Path pem(String file, String type, byte[] der) throws Exception {
        return Files.writeString(dir.resolve(file), "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(der) + "\n-----END " + type + "-----\n");
    }
}
