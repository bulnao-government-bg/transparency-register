package bg.bulnao.trbg.m08.adapter.in.security.saml;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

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
        log.warn("еАвт ACS отказ — {}", detail);
        String message = URLEncoder.encode("Неуспешна идентификация през еАвтентикация.", StandardCharsets.UTF_8);
        response.sendRedirect(eauthProperties.frontendCallbackUrl() + "?error=" + message);
    }
}
