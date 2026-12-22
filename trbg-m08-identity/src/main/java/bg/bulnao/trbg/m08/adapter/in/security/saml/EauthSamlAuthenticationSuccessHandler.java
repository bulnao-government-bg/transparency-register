package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;
import bg.bulnao.trbg.m08.application.EauthLoginService;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * ACS success handler — Spring Security ({@code OpenSaml4AuthenticationProvider}, вградено в
 * {@code .saml2Login()}) вече е валидирал подписа/условията на SAML Response-a, преди тази точка
 * изобщо да се стигне. Тук решаваме какво следва за доказаната самоличност: има акаунт → вход (СЪЩАТА
 * проверка като мок JSON потока, виж {@link EauthLoginService}), няма → билет за регистрация
 * ({@link EauthSignupTicketStore}). Браузърът се пренасочва обратно към SPA с еднократен код вместо
 * голия JWT/билет в URL-а (виж {@link EauthOneTimeCodeStore}).
 */
@Component
public class EauthSamlAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final EauthLoginService eauthLoginService;
    private final JwtService jwtService;
    private final EauthOneTimeCodeStore codeStore;
    private final EauthSignupTicketStore signupTickets;
    private final EauthProperties eauthProperties;

    public EauthSamlAuthenticationSuccessHandler(EauthLoginService eauthLoginService, JwtService jwtService,
                                                  EauthOneTimeCodeStore codeStore, EauthSignupTicketStore signupTickets,
                                                  EauthProperties eauthProperties) {
        this.eauthLoginService = eauthLoginService;
        this.jwtService = jwtService;
        this.codeStore = codeStore;
        this.signupTickets = signupTickets;
        this.eauthProperties = eauthProperties;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                         Authentication authentication) throws IOException {
        try {
            String state = (String) request.getAttribute(EauthInMemoryAuthenticationRequestRepository.STATE_ATTRIBUTE);
            if (state == null) {
                throw new DomainException("Входът трябва да се започне от страницата за вход на портала.");
            }
            VerifiedIdentity identity = EauthIdentityParser.parse((Saml2AuthenticatedPrincipal) authentication.getPrincipal());
            EauthExchangeResult result = eauthLoginService.needsSignup(identity.personIdentifier())
                    ? EauthExchangeResult.needsSignup(signupTickets.issue(identity, state))
                    : EauthExchangeResult.loggedIn(loginResponse(eauthLoginService.authenticate(identity.personIdentifier())));
            redirect(response, "code", codeStore.store(result, state));
        } catch (DomainException e) {
            redirect(response, "error", e.getMessage());
        }
    }

    private LoginResponse loginResponse(UserAccount account) {
        String token = jwtService.issue(account.id(), account.username(), account.role().name());
        return new LoginResponse(token, account.username(), account.role().name(), account.authorityBodyCode(),
                account.fullName());
    }

    private void redirect(HttpServletResponse response, String param, String value) throws IOException {
        String url = eauthProperties.frontendCallbackUrl() + "?" + param + "="
                + URLEncoder.encode(value, StandardCharsets.UTF_8);
        response.sendRedirect(url);
    }
}
