package bg.bulnao.trbg.m08.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthExchangeResult;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthOneTimeCodeStore;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthProperties;
import bg.bulnao.trbg.m08.application.EauthLoginService;
import bg.bulnao.trbg.m08.application.EauthSignupService;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.AuthenticatedIdentity;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.out.IdentityProviderPort;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;

/**
 * Вход/регистрация — изцяло eAuth-базирани (чл. 5, ал. 2, т. 1–3 ЗЕУ, ниво
 * "високо"/{@link bg.bulnao.trbg.m08.domain.AssuranceLevel#HIGH}). Реалният еАвт 2.0 е SAML 2.0
 * Web Browser SSO (не OpenID Connect) — браузърен redirect, обслужен директно от Spring Security
 * ({@code .saml2Login()} в {@code SecurityConfig}, виж {@code EauthSamlConfig}
 * /{@code EauthSamlAuthenticationSuccessHandler}), не през JSON ендпойнтите тук.
 * {@code credentialToken} по-долу е dev mock симулация на резултата от подписването (виж
 * {@code MockIdentityProviderAdapter}) — активна по подразбиране ({@code trbg.eauth.mode=mock}),
 * паралелно на реалния SAML2 поток, не като заместена от него.
 */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final UserAccountService userAccountService;
    private final JwtService jwtService;
    /** Мок портовете съществуват САМО при {@code trbg.eauth.mode=mock} — затова {@link ObjectProvider}, не директно. */
    private final ObjectProvider<IdentityProviderPort> identityProviderPort;
    private final ObjectProvider<NaturalPersonLookupPort> naturalPersonLookupPort;
    /** Проверката "акаунт съществува/активен/позволена роля" — споделена с реалния SAML2 поток
     * (виж {@code EauthSamlAuthenticationSuccessHandler}), затова е отделен service, не inline тук. */
    private final EauthLoginService eauthLoginService;
    /** Размяна на еднократния код от SAML2 ACS redirect-а за JWT (виж {@link #exchangeSamlCode}). */
    private final EauthOneTimeCodeStore samlCodeStore;
    private final EauthProperties eauthProperties;
    /** Регистрацията с журнален запис — същата услуга като при реалния еАвт. */
    private final EauthSignupService signupService;

    AuthController(UserAccountService userAccountService, JwtService jwtService,
                   ObjectProvider<IdentityProviderPort> identityProviderPort,
                   ObjectProvider<NaturalPersonLookupPort> naturalPersonLookupPort,
                   EauthLoginService eauthLoginService, EauthOneTimeCodeStore samlCodeStore,
                   EauthProperties eauthProperties, EauthSignupService signupService) {
        this.signupService = signupService;
        this.userAccountService = userAccountService;
        this.jwtService = jwtService;
        this.identityProviderPort = identityProviderPort;
        this.naturalPersonLookupPort = naturalPersonLookupPort;
        this.eauthLoginService = eauthLoginService;
        this.samlCodeStore = samlCodeStore;
        this.eauthProperties = eauthProperties;
    }

    /** Публична диагностика за фронтенда — кой вход да покаже (dev mock ЕГН/ЛНЧ панел или бутон
     * "Влез с еАвтентикация" към SAML2 redirect-а), виж {@code EauthPanel.jsx}/{@code LoginPage.jsx}. */
    @GetMapping("/eauth/config")
    ResponseEntity<EauthConfigResponse> eauthConfig() {
        return ResponseEntity.ok(new EauthConfigResponse(eauthProperties.mode().name().toLowerCase()));
    }

    /**
     * Стъпка 1 на регистрацията — eAuth идентификация, БЕЗ да се създава потребител.
     *
     * <p>Публичен ендпойнт. В production името ще идва от claims-овете на eAuth
     * assertion-а (лицето вече е доказало самоличността си пред МЕУ) — тук, в dev
     * mock-а, {@code naturalPersonLookupPort} връща реалистично име само за seed
     * тестовите ЕГН и фиксиран generic низ иначе, за да не е оракул за произволно ЕГН.
     */
    @PostMapping("/eauth/identify")
    ResponseEntity<IdentifyResponse> identify(@RequestBody EauthCredential request) {
        if (!mockMode()) {
            return ResponseEntity.notFound().build();
        }
        AuthenticatedIdentity identity = identityProviderPort.getObject().authenticate(request.credentialToken());
        String fullName = naturalPersonLookupPort.getObject().lookup(identity.personIdentifier()).fullName();
        return ResponseEntity.ok(new IdentifyResponse(identity.personIdentifier(), fullName,
                identity.assuranceLevel().name()));
    }

    @PostMapping("/eauth/login")
    ResponseEntity<LoginResponse> eauthLogin(@RequestBody EauthCredential request) {
        if (!mockMode()) {
            return ResponseEntity.notFound().build();
        }
        AuthenticatedIdentity identity = identityProviderPort.getObject().authenticate(request.credentialToken());
        UserAccount account = eauthLoginService.authenticate(identity.personIdentifier());
        return ResponseEntity.ok(toLoginResponse(account));
    }

    /**
     * Dev mock ендпойнтите ({@code identify}/{@code login}/{@code signup/*}) приемат ЕГН от клиента като
     * „самоличност" без никаква проверка — съществуват САМО при {@code trbg.eauth.mode=mock}. Във всеки друг режим
     * (tr-test, продукция) връщат 404; иначе всеки би могъл да влезе като произволен потребител, вкл. администратор.
     */
    private boolean mockMode() {
        return eauthProperties.mode() == EauthProperties.Mode.MOCK;
    }

    /** Стъпка 2 на реалния SAML2 вход — SPA-то обменя еднократния код от ACS redirect-а
     * ({@code ?code=...}) за JWT или за билет за регистрация (виж {@code EauthSamlAuthenticationSuccessHandler}). */
    @PostMapping("/eauth/saml/exchange")
    ResponseEntity<EauthExchangeResult> exchangeSamlCode(@RequestBody EauthSamlExchangeRequest request) {
        EauthExchangeResult result = samlCodeStore.consume(request.code(), request.state())
                .orElseThrow(() -> new DomainException("Невалиден или изтекъл код за оторизация."));
        return ResponseEntity.ok(result);
    }

    /**
     * Подновява сесията с нов 30-мин прозорец (абсолютен таван 8 ч от входа). Фронтендът го вика САМО при
     * реална активност на потребителя (клик/клавиш), не от фонови poll заявки — иначе сесията би била
     * безсмъртна и автоматичният изход след 30 мин неактивност не би действал. Изисква валиден токен
     * ({@code /api/**} е authenticated); деактивиран акаунт го отхвърля още {@code JwtAuthenticationFilter}.
     */
    @PostMapping("/refresh")
    ResponseEntity<RefreshResponse> refresh(@RequestHeader("Authorization") String authorization) {
        try {
            return jwtService.refresh(authorization.substring("Bearer ".length()))
                    .map(token -> ResponseEntity.ok(new RefreshResponse(token)))
                    .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
        } catch (io.jsonwebtoken.JwtException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    @PostMapping("/eauth/signup/interest-representative")
    ResponseEntity<LoginResponse> signUpInterestRepresentative(@RequestBody InterestRepresentativeSignupRequest request) {
        if (!mockMode()) {
            return ResponseEntity.notFound().build();
        }
        if (!request.consentAccepted()) {
            throw new DomainException("Трябва да потвърдите, че сте запознати с реда за вписване.");
        }
        UserAccount account = signupService.signUpInterestRepresentative(
                new VerifiedIdentity(request.personIdentifier(), null), clientName(request.fullName()));
        return ResponseEntity.status(HttpStatus.CREATED).body(toLoginResponse(account));
    }

    @PostMapping("/eauth/signup/institution-admin")
    ResponseEntity<AccountResponse> signUpInstitutionAdmin(@RequestBody InstitutionAdminSignupRequest request) {
        if (!mockMode()) {
            return ResponseEntity.notFound().build();
        }
        byte[] document = request.authorizationDocumentBase64() == null ? null
                : Base64.getDecoder().decode(request.authorizationDocumentBase64());
        UserAccount account = signupService.signUpInstitutionAdmin(
                new VerifiedIdentity(request.personIdentifier(), null), clientName(request.fullName()),
                request.authorityBodyCode(), document, request.email());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(account));
    }

    /** Само за диагностика на фронтенда след JwtAuthenticationFilter — изисква валиден Bearer токен. */
    @GetMapping("/me")
    ResponseEntity<LoginResponse> me() {
        Actor.Person actor = CurrentActor.require();
        TrbgUserDetails userDetails = (TrbgUserDetails) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ResponseEntity.ok(new LoginResponse(null, actor.identifier(), actor.role().name(),
                userDetails.authorityBodyCode(), userDetails.fullName()));
    }

    private static EauthSignupService.ResolvedName clientName(String fullName) {
        return new EauthSignupService.ResolvedName(fullName, EauthSignupService.NameSource.CLIENT);
    }

    private LoginResponse toLoginResponse(UserAccount account) {
        String token = jwtService.issue(account.id(), account.username(), account.role().name());
        return new LoginResponse(token, account.username(), account.role().name(), account.authorityBodyCode(),
                account.fullName());
    }

    private static AccountResponse toResponse(UserAccount account) {
        return new AccountResponse(account.id().toString(), account.role().name(), account.fullName(),
                account.registrationStatus().name());
    }

    record EauthCredential(String credentialToken) {
    }

    record IdentifyResponse(String personIdentifier, String fullName, String assuranceLevel) {
    }

    record InterestRepresentativeSignupRequest(String personIdentifier, String fullName, boolean consentAccepted) {
    }

    record InstitutionAdminSignupRequest(String personIdentifier, String fullName, String authorityBodyCode,
                                          String authorizationDocumentBase64, String email) {
    }

    record AccountResponse(String id, String role, String fullName, String registrationStatus) {
    }

    record EauthConfigResponse(String mode) {
    }

    record RefreshResponse(String token) {
    }

    record EauthSamlExchangeRequest(String code, String state) {
    }
}
