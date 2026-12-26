package bg.bulnao.trbg.m08.adapter.in.security.saml;

import net.shibboleth.shared.xml.SerializeSupport;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.util.XMLObjectSupport;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Conditions;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.Subject;
import org.opensaml.saml.saml2.core.SubjectConfirmation;
import org.opensaml.saml.saml2.core.SubjectConfirmationData;
import org.opensaml.saml.saml2.encryption.Encrypter;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.encryption.support.DataEncryptionParameters;
import org.opensaml.xmlsec.encryption.support.KeyEncryptionParameters;
import org.opensaml.xmlsec.signature.SignableXMLObject;
import org.opensaml.xmlsec.signature.Signature;
import org.opensaml.xmlsec.signature.support.Signer;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.core.OpenSamlInitializationService;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationToken;
import org.springframework.security.saml2.provider.service.authentication.Saml2PostAuthenticationRequest;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;

import javax.xml.namespace.QName;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Продукционната еАвт криптира assertion-а със сертификата от нашата метадата (без него спира с „Key encryption
 * credential and contained key are required"). Тестовата не криптира и там нямаме ключ. */
class EauthEncryptedResponseTest {

    private static final String IDP = "https://idp.example";
    private static final String ACS = "https://sp.example/login/saml2/sso/eauth";
    private static final String REQUEST_ID = "REQ1";

    @TempDir
    Path dir;

    private final EauthSamlConfig config = new EauthSamlConfig();
    private KeyPair idpKey;
    private X509Certificate idpCertificate;
    private KeyPair spKey;
    private X509Certificate spCertificate;
    private String idpMetadata;
    private String assertionInResponseTo = REQUEST_ID;
    private boolean plainAssertion;
    private Consumer<Assertion> afterSigning = assertion -> { };

    @BeforeEach
    void keys() throws Exception {
        OpenSamlInitializationService.initialize();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        idpKey = generator.generateKeyPair();
        idpCertificate = certificate(idpKey);
        spKey = generator.generateKeyPair();
        spCertificate = certificate(spKey);
    }

    @Test
    void metadata_with_a_key_publishes_the_encryption_certificate() throws Exception {
        assertThat(metadata(true)).contains("use=\"signing\"", "use=\"encryption\"",
                "AuthnRequestsSigned=\"true\"", "WantAssertionsSigned=\"true\"");
    }

    @Test
    void metadata_without_a_key_stays_as_registered_for_the_test_environment() throws Exception {
        assertThat(metadata(false)).contains("AssertionConsumerService")
                .doesNotContain("KeyDescriptor", "AuthnRequestsSigned", "WantAssertionsSigned");
    }

    @Test
    void encrypted_assertion_in_a_signed_response_is_accepted() throws Exception {
        assertThat(authenticate(response(true, false)).isAuthenticated()).isTrue();
    }

    /** Така отговаря продукционната еАвт: пликът е без подпис, а подписът е вътре в криптираната част. */
    @Test
    void encrypted_signed_assertion_in_an_unsigned_response_is_accepted() throws Exception {
        assertThat(authenticate(response(false, true)).isAuthenticated()).isTrue();
    }

    /** Сертификатът ни за криптиране е публичен — всеки може да криптира с него, затова подписът е задължителен. */
    @Test
    void encrypted_assertion_without_any_signature_is_rejected() throws Exception {
        assertRejected(response(false, false), "unsigned");
    }

    @Test
    void assertion_changed_after_signing_is_rejected() throws Exception {
        afterSigning = assertion -> assertion.getSubject().getNameID().setValue("another");
        assertRejected(response(false, true), "signature");
    }

    @Test
    void assertion_signed_with_a_foreign_key_is_rejected() throws Exception {
        String registered = metadataXml();
        idpKey = spKey;
        idpCertificate = spCertificate;
        String response = response(false, true);
        idpMetadata = registered;
        assertRejected(response, "signature");
    }

    /** Пликът не е подписан и InResponseTo в него може да се подмени — важи този от подписания assertion. */
    @Test
    void assertion_issued_for_another_request_is_rejected() throws Exception {
        assertionInResponseTo = "OTHER";
        assertRejected(response(false, true), "");
        assertionInResponseTo = REQUEST_ID;
        assertThat(authenticate(response(false, true)).isAuthenticated()).isTrue();
    }

    @Test
    void unsigned_assertion_next_to_a_signed_encrypted_one_is_rejected() throws Exception {
        plainAssertion = true;
        assertRejected(response(false, true), "unsigned");
    }

    @Test
    void assertion_encrypted_for_another_key_is_rejected_without_a_server_error() throws Exception {
        String response = response(false, true);
        spKey = idpKey;
        spCertificate = idpCertificate;
        assertRejected(response, "");
    }

    @Test
    void malformed_response_is_rejected_without_a_server_error() {
        assertRejected("<not-saml", "");
    }

    private void assertRejected(String response, String message) {
        assertThatThrownBy(() -> authenticate(response))
                .isInstanceOf(Saml2AuthenticationException.class).hasMessageContaining(message);
    }

    private Authentication authenticate(String response) throws Exception {
        RelyingPartyRegistration registration = repository(true).findByRegistrationId("eauth").mutate()
                .assertionConsumerServiceLocation(ACS).build();
        var request = Saml2PostAuthenticationRequest.withRelyingPartyRegistration(registration)
                .samlRequest("request").id(REQUEST_ID).build();
        return new EauthAuthenticationProvider().authenticate(new Saml2AuthenticationToken(registration, response, request));
    }

    private String metadata(boolean withKey) throws Exception {
        var request = new MockHttpServletRequest("GET", "/saml2/service-provider-metadata/eauth");
        request.setServletPath("/saml2/service-provider-metadata/eauth");
        return config.eauthMetadataResponseResolver(repository(withKey)).resolve(request).getMetadata();
    }

    private RelyingPartyRegistrationRepository repository(boolean withKey) throws Exception {
        Path metadata = Files.writeString(dir.resolve("idp.xml"), idpMetadata != null ? idpMetadata : metadataXml());
        String key = withKey ? pem("sp.key", "PRIVATE KEY", spKey.getPrivate().getEncoded()) : null;
        String cert = withKey ? pem("sp.crt", "CERTIFICATE", spCertificate.getEncoded()) : null;
        var env = new EauthProperties.EnvironmentConfig(metadata.toUri().toString(), "1.2.3", "1.2.3.4", "HIGH",
                withKey, key, cert);
        return config.eauthRelyingPartyRegistrationRepository(new EauthProperties(EauthProperties.Mode.SAML,
                EauthProperties.Environment.PROD, null, "https://sp.example", null, env));
    }

    private String metadataXml() throws Exception {
        return """
                <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata" entityID="%s">
                <md:IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                <md:KeyDescriptor use="signing"><ds:KeyInfo xmlns:ds="http://www.w3.org/2000/09/xmldsig#"><ds:X509Data>
                <ds:X509Certificate>%s</ds:X509Certificate></ds:X509Data></ds:KeyInfo></md:KeyDescriptor>
                <md:SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                 Location="https://idp.example/sso"/></md:IDPSSODescriptor></md:EntityDescriptor>
                """.formatted(IDP, Base64.getEncoder().encodeToString(idpCertificate.getEncoded()));
    }

    private String response(boolean signResponse, boolean signAssertion) throws Exception {
        Instant now = Instant.now();
        NameID nameId = build(NameID.DEFAULT_ELEMENT_NAME);
        nameId.setValue("person");
        SubjectConfirmationData data = build(SubjectConfirmationData.DEFAULT_ELEMENT_NAME);
        data.setRecipient(ACS);
        data.setInResponseTo(assertionInResponseTo);
        data.setNotOnOrAfter(now.plusSeconds(300));
        SubjectConfirmation confirmation = build(SubjectConfirmation.DEFAULT_ELEMENT_NAME);
        confirmation.setMethod(SubjectConfirmation.METHOD_BEARER);
        confirmation.setSubjectConfirmationData(data);
        Subject subject = build(Subject.DEFAULT_ELEMENT_NAME);
        subject.setNameID(nameId);
        subject.getSubjectConfirmations().add(confirmation);
        Conditions conditions = build(Conditions.DEFAULT_ELEMENT_NAME);
        conditions.setNotBefore(now.minusSeconds(60));
        conditions.setNotOnOrAfter(now.plusSeconds(300));
        Assertion assertion = build(Assertion.DEFAULT_ELEMENT_NAME);
        assertion.setID("A1");
        assertion.setIssueInstant(now);
        assertion.setIssuer(issuer());
        assertion.setSubject(subject);
        assertion.setConditions(conditions);
        if (signAssertion) {
            sign(assertion);
            afterSigning.accept(assertion);
        }

        var dataEncryption = new DataEncryptionParameters();
        dataEncryption.setAlgorithm("http://www.w3.org/2009/xmlenc11#aes256-gcm");
        var keyEncryption = new KeyEncryptionParameters();
        keyEncryption.setAlgorithm("http://www.w3.org/2001/04/xmlenc#rsa-oaep-mgf1p");
        keyEncryption.setEncryptionCredential(new BasicX509Credential(spCertificate));

        StatusCode code = build(StatusCode.DEFAULT_ELEMENT_NAME);
        code.setValue(StatusCode.SUCCESS);
        Status status = build(Status.DEFAULT_ELEMENT_NAME);
        status.setStatusCode(code);
        Response response = build(Response.DEFAULT_ELEMENT_NAME);
        response.setID("R1");
        response.setIssueInstant(now);
        response.setDestination(ACS);
        response.setInResponseTo(REQUEST_ID);
        response.setIssuer(issuer());
        response.setStatus(status);
        response.getEncryptedAssertions().add(new Encrypter(dataEncryption, keyEncryption).encrypt(assertion));
        if (plainAssertion) {
            Assertion plain = XMLObjectSupport.cloneXMLObject(assertion);
            plain.setSignature(null);
            plain.setID("A2");
            response.getAssertions().add(plain);
        }
        if (signResponse) {
            sign(response);
        }
        return SerializeSupport.nodeToString(XMLObjectSupport.marshall(response));
    }

    private void sign(SignableXMLObject object) throws Exception {
        Signature signature = build(Signature.DEFAULT_ELEMENT_NAME);
        signature.setSigningCredential(new BasicX509Credential(idpCertificate, idpKey.getPrivate()));
        signature.setSignatureAlgorithm("http://www.w3.org/2001/04/xmldsig-more#rsa-sha256");
        signature.setCanonicalizationAlgorithm("http://www.w3.org/2001/10/xml-exc-c14n#");
        object.setSignature(signature);
        XMLObjectSupport.marshall(object);
        Signer.signObject(signature);
    }

    private static Issuer issuer() {
        Issuer issuer = build(Issuer.DEFAULT_ELEMENT_NAME);
        issuer.setValue(IDP);
        return issuer;
    }

    @SuppressWarnings("unchecked")
    private static <T extends XMLObject> T build(QName name) {
        return (T) XMLObjectProviderRegistrySupport.getBuilderFactory().getBuilder(name).buildObject(name);
    }

    private static X509Certificate certificate(KeyPair pair) throws Exception {
        X500Name name = new X500Name("CN=test");
        Instant now = Instant.now();
        return new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name, BigInteger.ONE,
                Date.from(now.minusSeconds(60)), Date.from(now.plusSeconds(86_400)), name, pair.getPublic())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate())));
    }

    private String pem(String file, String type, byte[] der) throws Exception {
        return Files.writeString(dir.resolve(file), "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(der) + "\n-----END " + type + "-----\n")
                .toString();
    }
}
