package bg.bulnao.trbg.m08.adapter.in.security.saml;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.util.XMLObjectSupport;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.StatusCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** ACS отказ/грешка (невалиден подпис, изтекъл Response, AuthnFailed — виж SAML_Failed.xml в
 * приложението) — пренасочва браузъра към SPA с {@code ?error=}, без технически детайли към
 * потребителя (те само биха стигнали до browser history). */
@Component
public class EauthSamlAuthenticationFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(EauthSamlAuthenticationFailureHandler.class);

    private final EauthProperties eauthProperties;

    public EauthSamlAuthenticationFailureHandler(EauthProperties eauthProperties) {
        this.eauthProperties = eauthProperties;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                         AuthenticationException exception) throws IOException {
        // Причината се логва само тук — към потребителя отива общо съобщение (виж класовия javadoc).
        // Saml2Error носи код като invalid_signature/invalid_in_response_to/invalid_assertion, без лични данни.
        String detail = exception instanceof Saml2AuthenticationException saml
                ? saml.getSaml2Error().getErrorCode() + ": " + saml.getSaml2Error().getDescription()
                : exception.getMessage();
        log.warn("еАвт ACS отказ — {}{}", detail, idpReason(exception));
        String message = URLEncoder.encode("Неуспешна идентификация през еАвтентикация.", StandardCharsets.UTF_8);
        response.sendRedirect(eauthProperties.frontendCallbackUrl() + "?error=" + message);
    }

    /** Подкодът и съобщението, с които еАвт обяснява отказа; празно, ако отговорът е Success или не се чете. */
    static String idpReason(AuthenticationException exception) {
        if (!(exception.getAuthenticationRequest() instanceof Saml2AuthenticationToken token)) {
            return "";
        }
        try {
            var xml = new ByteArrayInputStream(token.getSaml2Response().getBytes(StandardCharsets.UTF_8));
            if (!(XMLObjectSupport.unmarshallFromInputStream(XMLObjectProviderRegistrySupport.getParserPool(), xml)
                    instanceof Response response) || response.getStatus() == null
                    || response.getStatus().getStatusCode() == null
                    || StatusCode.SUCCESS.equals(response.getStatus().getStatusCode().getValue())) {
                return "";
            }
            var subcode = response.getStatus().getStatusCode().getStatusCode();
            var message = response.getStatus().getStatusMessage();
            return " | подкод: " + forLog(subcode == null ? null : subcode.getValue())
                    + " | съобщение: " + forLog(message == null ? null : message.getValue());
        } catch (Exception e) {
            return "";   // причината за отказа вече е в основното съобщение
        }
    }

    /** ACS е публичен и текстът не е проверен: един ред, ограничена дължина, без дълги числа (ЕГН/ЛНЧ). */
    private static String forLog(String text) {
        if (text == null || text.isBlank()) {
            return "няма";
        }
        String clean = text.strip().replaceAll("[\\p{C}\\p{Zl}\\p{Zp}\\s]+", " ").replaceAll("\\d{6,}", "***");
        return clean.length() > 300 ? clean.substring(0, 300) + "…" : clean;
    }
}
