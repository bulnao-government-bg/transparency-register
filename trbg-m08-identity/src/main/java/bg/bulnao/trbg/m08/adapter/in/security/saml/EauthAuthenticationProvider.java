package bg.bulnao.trbg.m08.adapter.in.security.saml;

import net.shibboleth.shared.xml.SerializeSupport;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.util.XMLObjectSupport;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.EncryptedAssertion;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.encryption.Decrypter;
import org.opensaml.saml.saml2.encryption.EncryptedElementTypeEncryptedKeyResolver;
import org.opensaml.security.credential.Credential;
import org.opensaml.security.credential.CredentialSupport;
import org.opensaml.xmlsec.encryption.support.ChainingEncryptedKeyResolver;
import org.opensaml.xmlsec.encryption.support.InlineEncryptedKeyResolver;
import org.opensaml.xmlsec.keyinfo.impl.CollectionKeyInfoCredentialResolver;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.core.OpenSamlInitializationService;
import org.springframework.security.saml2.core.Saml2Error;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationToken;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Продукционната еАвт криптира assertion-а, но не подписва Response-а около него, а Spring отказва да декриптира
 * неподписан Response. Тук само се декриптира; <b>всички</b> проверки остават на {@link OpenSaml5AuthenticationProvider},
 * който при неподписан Response изисква валиден подпис на еАвт върху всеки assertion. Криптирането само по себе си не
 * доказва подател — сертификатът ни за него е публичен.
 */
public class EauthAuthenticationProvider implements AuthenticationProvider {

    static {
        OpenSamlInitializationService.initialize();
    }

    private final AuthenticationProvider delegate = new OpenSaml5AuthenticationProvider();

    @Override
    public Authentication authenticate(Authentication authentication) {
        return delegate.authenticate(withDecryptedAssertions((Saml2AuthenticationToken) authentication));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return Saml2AuthenticationToken.class.isAssignableFrom(authentication);
    }

    private static Saml2AuthenticationToken withDecryptedAssertions(Saml2AuthenticationToken token) {
        try {
            var xml = new ByteArrayInputStream(token.getSaml2Response().getBytes(StandardCharsets.UTF_8));
            if (!(XMLObjectSupport.unmarshallFromInputStream(XMLObjectProviderRegistrySupport.getParserPool(), xml)
                    instanceof Response response)
                    || response.isSigned() || response.getEncryptedAssertions().isEmpty()) {
                return token;
            }
            Decrypter decrypter = decrypter(token);
            List<Assertion> decrypted = new ArrayList<>();
            for (EncryptedAssertion encrypted : response.getEncryptedAssertions()) {
                decrypted.add(decrypter.decrypt(encrypted));
            }
            response.getEncryptedAssertions().clear();
            response.getAssertions().addAll(decrypted);
            var result = new Saml2AuthenticationToken(token.getRelyingPartyRegistration(),
                    SerializeSupport.nodeToString(XMLObjectSupport.marshall(response)), token.getAuthenticationRequest());
            result.setDetails(token.getDetails());
            return result;
        } catch (Exception e) {
            // Без съобщението на причината: то може да носи части от отговора, а описанието отива в лога.
            throw new Saml2AuthenticationException(Saml2Error.decryptionError(
                    "Отговорът на еАвт не може да се прочете или декриптира (" + e.getClass().getSimpleName() + ")"), e);
        }
    }

    private static Decrypter decrypter(Saml2AuthenticationToken token) {
        List<Credential> keys = new ArrayList<>();
        token.getRelyingPartyRegistration().getDecryptionX509Credentials().forEach(key ->
                keys.add(CredentialSupport.getSimpleCredential(key.getCertificate(), key.getPrivateKey())));
        // Ключът може да е в самия EncryptedData или до него, в EncryptedAssertion.
        var decrypter = new Decrypter(null, new CollectionKeyInfoCredentialResolver(keys), new ChainingEncryptedKeyResolver(
                List.of(new InlineEncryptedKeyResolver(), new EncryptedElementTypeEncryptedKeyResolver())));
        decrypter.setRootInNewDocument(true);
        return decrypter;
    }
}
