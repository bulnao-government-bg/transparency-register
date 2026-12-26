package bg.bulnao.trbg.config;

import bg.bulnao.trbg.m08.adapter.in.security.JwtAuthenticationFilter;
import bg.bulnao.trbg.m08.adapter.in.security.PartnerJwtAuthenticationFilter;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthAuthenticationProvider;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlAuthenticationFailureHandler;
import bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlAuthenticationSuccessHandler;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.saml2.provider.service.web.authentication.Saml2AuthenticationRequestResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Централна конфигурация на достъпа за REST API-то (раздел "Уеб интерфейс" —
 * вход само през eAuth, никъде няма поле за парола). Два паралелни входа:
 * dev mock JSON поток ({@code trbg.eauth.mode=mock}, по подразбиране — виж
 * {@code AuthController}/{@code IdentityProviderPort}) и реалният SAML2 SSO поток
 * ({@code trbg.eauth.mode=saml} — {@code .saml2Login()} по-долу, виж
 * {@code bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlConfig}).
 *
 * <p>Ролевият модел следва {@code kernel.Actor.Role} и трите зони на уеб
 * интерфейса: (1) публична справка — без вход; (2) публична след вход —
 * самостоятелна регистрация в регистъра (М02) и вписване на срещи (М04) от
 * външните роли; (3) вътрешен back-office (М01 одобрение, М03, М05 write,
 * М09 съгласуване, М10, М13) — само {@code AUDIT_OFFICE_OFFICIAL}/{@code ADMINISTRATOR}.
 *
 * <p>Само фронтендът на зони (1)+(2) — {@code trbg-web-public} — е вграден в
 * тази jar (виж {@link SpaController}); {@code trbg-web-backoffice} (зона 3)
 * е нарочно отделен деплоймънт (виж README-то му) — CORS-ът тук допуска
 * неговия origin, но самите му статични файлове не се сервират оттук.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] EXTERNAL_SELF_SERVICE_ROLES =
            {"INTEREST_REPRESENTATIVE", "LEGAL_REPRESENTATIVE", "AUTHORIZED_PERSON"};
    private static final String[] INTERNAL_ROLES = {"AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"};
    /** Обвързването на срещи с проекти на актове (чл. 11 от Наредбата) е достъпно за двете
     * институционални роли по чл. 5 наравно — CALENDAR_USER/INSTITUTION_ADMIN протоколират и
     * управляват срещите на институцията. */
    private static final String[] DRAFT_ACT_ROLES =
            {"CALENDAR_USER", "INSTITUTION_ADMIN", "AUDIT_OFFICE_OFFICIAL", "ADMINISTRATOR"};
    /** Институционалната страна по чл. 5 протоколира срещи (чл. 10 от Наредбата) — служителят с
     * CALENDAR_USER и администраторът на институцията наравно; представителят на интереси НЯМА
     * право да въвежда/редактира/оттегля срещи, само да ги преглежда. */
    private static final String[] MEETING_WRITE_ROLES = {"CALENDAR_USER", "INSTITUTION_ADMIN"};

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final PartnerJwtAuthenticationFilter partnerJwtAuthenticationFilter;
    private final List<String> allowedOrigins;
    /** {@code trbg.eauth.mode=saml} → регистрира и SAML2 SSO към еАвт 2.0 (виж
     * {@code bg.bulnao.trbg.m08.adapter.in.security.saml.EauthSamlConfig}). По подразбиране
     * ({@code mock}) остава изключено — нито един от SAML beans-ите по-долу не се докосва,
     * няма мрежов достъп при dev/mock старт. */
    private final boolean eauthSamlEnabled;
    private final ObjectProvider<Saml2AuthenticationRequestResolver> eauthAuthenticationRequestResolver;
    private final EauthSamlAuthenticationSuccessHandler eauthSamlSuccessHandler;
    private final EauthSamlAuthenticationFailureHandler eauthSamlFailureHandler;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                           PartnerJwtAuthenticationFilter partnerJwtAuthenticationFilter,
                           @Value("${trbg.web.allowed-origins:http://localhost:5173,http://localhost:5174}") List<String> allowedOrigins,
                           @Value("${trbg.eauth.mode:mock}") String eauthMode,
                           ObjectProvider<Saml2AuthenticationRequestResolver> eauthAuthenticationRequestResolver,
                           EauthSamlAuthenticationSuccessHandler eauthSamlSuccessHandler,
                           EauthSamlAuthenticationFailureHandler eauthSamlFailureHandler) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.partnerJwtAuthenticationFilter = partnerJwtAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
        this.eauthSamlEnabled = "saml".equalsIgnoreCase(eauthMode);
        this.eauthAuthenticationRequestResolver = eauthAuthenticationRequestResolver;
        this.eauthSamlSuccessHandler = eauthSamlSuccessHandler;
        this.eauthSamlFailureHandler = eauthSamlFailureHandler;
    }

    /**
     * Партньорска равнина ({@code /api/v1/partner/**}) — OAuth2 client-credentials, отделно
     * от потребителския вход. Актьор {@code Actor.InstitutionSystem}. Виж ADR-0003.
     * {@code @Order(1)} — има {@code securityMatcher}, затова хваща само партньорските
     * пътища; всичко останало пада на потребителската верига по-долу.
     * ponytail: проверката за {@code X-Internal-Gateway} тайната (Q15/ADR-0003) идва с
     * nginx конфига (следващ срез) — сега партньорската верига работи и без нея.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain partnerSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/v1/partner/**")
                .cors(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        (request, response, ex) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/partner/token").permitAll()
                        .anyRequest().hasRole("PARTNER"))
                .addFilterBefore(partnerJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Неавтентикиран (липсващ/изтекъл токен) → 401, а не default 403 — така
                // клиентът различава „изтекла сесия" (401 → изход/логин) от „нямаш право за
                // този ресурс" (403 → показва грешка, без изход). Виж trbg-web-*/src/api/client.js.
                .exceptionHandling(e -> e.authenticationEntryPoint(
                        (request, response, ex) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        // --- Публична справка (М06/М07) и вход/регистрация — без автентикация ---
                        .requestMatchers("/api/v1/public/**", "/api/v1/open-data/**", "/api/v1/nomenclatures/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/eauth/identify", "/api/v1/auth/eauth/login",
                                "/api/v1/auth/eauth/saml/exchange", "/api/v1/auth/eauth/saml/signup/*",
                                "/api/v1/auth/eauth/signup/interest-representative",
                                "/api/v1/auth/eauth/signup/institution-admin",
                                // Служебният вход с КЕП и аварийният достъп правят собствена проверка
                                // (хедър от nginx / loopback + токен) — виж bg.bulnao.trbg.backoffice.
                                "/api/v1/auth/cert", "/api/v1/auth/break-glass").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/eauth/config").permitAll()
                        // SAML2 SSO handshake ендпойнтите на еАвт 2.0 (виж EauthSamlConfig) — по дефиниция
                        // пред-автентикационни: /saml2/authenticate/eauth (redirect старт), ACS-ът
                        // (/login/saml2/sso/eauth, POST от еАвт с подписания SAMLResponse) и
                        // /saml2/service-provider-metadata/eauth (SP метадата, регистрирана пред ДАЕУ).
                        // Активни само при trbg.eauth.mode=saml — иначе .saml2Login()/.saml2Metadata() не
                        // се извикват изобщо и тези пътища просто не съществуват.
                        .requestMatchers("/saml2/**", "/login/saml2/sso/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()

                        // --- Вътрешен back-office (част 3) ---
                        // Административно управление на потребители (одобрение на
                        // INSTITUTION_ADMIN заявки, CRUD) — само системният ADMINISTRATOR,
                        // съзнателно по-тясно от INTERNAL_ROLES (AUDIT_OFFICE_OFFICIAL няма достъп).
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRATOR")
                        // Одитен журнал (М12) — търсене из журнала на действията и проверка на
                        // целостта му (чл. 12, ал. 9 НОИИСРЕАУ), само системният ADMINISTRATOR.
                        .requestMatchers("/api/v1/journal/**").hasRole("ADMINISTRATOR")
                        // Равнение с външните регистри (М03): преглед и служебно прилагане на промени
                        // по партиди — само ADMINISTRATOR (не и AUDIT_OFFICE_OFFICIAL).
                        .requestMatchers("/api/v1/reconciliation/**").hasRole("ADMINISTRATOR")
                        // Self-service на институционален админ (собствена институция по чл. 5) —
                        // trbg-web-public, НЕ back-office (виж InstitutionUserController javadoc).
                        .requestMatchers("/api/v1/institution/**").hasRole("INSTITUTION_ADMIN")
                        .requestMatchers("/api/v1/review-queue/**").hasAnyRole(INTERNAL_ROLES)
                        .requestMatchers(HttpMethod.POST, "/api/v1/registry-records/*/approve",
                                "/api/v1/registry-records/*/request-corrections",
                                "/api/v1/registry-records/*/deregister-officially").hasAnyRole(INTERNAL_ROLES)
                        // Документите на подаването (декларации, пълномощно, приложения; PDF) — съдържат лични данни на
                        // деклариращия/упълномощителя, само длъжностното лице/системният
                        // администратор ги преглежда (к6).
                        // Тези правила нарочно не са по метод: HEAD изпълнява същия метод на контролера като GET.
                        .requestMatchers("/api/v1/registry-records/*/declaration/documents",
                                "/api/v1/registry-records/*/declaration/documents/*")
                        .hasAnyRole(INTERNAL_ROLES)
                        .requestMatchers("/api/v1/reporting/**").hasAnyRole(INTERNAL_ROLES)
                        // Собствената пощенска кутия (по партида, с ownership проверка в
                        // NotificationController) и маркиране на прочетено — за всеки логнат
                        // потребител, не само вътрешните роли; изпращане/шаблони/служебната
                        // опашка по роля си остават вътрешни (общото правило по-долу).
                        .requestMatchers(HttpMethod.GET, "/api/v1/notifications/by-registry-record/*").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/notifications/inbox").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/notifications/unread-count").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/notifications/without-target").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/notifications/*/read").authenticated()
                        // Изходящите е-писма (с адреси) и редакцията на шаблоните — само системният
                        // администратор (решение 2026-11-23, docs/email-notifications.md).
                        .requestMatchers("/api/v1/notifications/emails", "/api/v1/notification-templates/**")
                        .hasRole("ADMINISTRATOR")
                        .requestMatchers("/api/v1/notifications/**").hasAnyRole(INTERNAL_ROLES)
                        .requestMatchers("/api/v1/draft-acts/**").hasAnyRole(DRAFT_ACT_ROLES)

                        // --- Публична самостоятелна регистрация в регистъра (част 2, М01/М02) ---
                        .requestMatchers(HttpMethod.POST, "/api/v1/registry-records/natural-persons",
                                "/api/v1/registry-records/legal-entities",
                                "/api/v1/registry-records/*/declaration", "/api/v1/registry-records/*/draft-acts")
                        .hasAnyRole(EXTERNAL_SELF_SERVICE_ROLES)
                        // Заявление за заличаване по чл. 16, ал. 1 ЗППИ (М02, docs/deregistration.md) —
                        // ownership проверка в DeregistrationRequestService.
                        .requestMatchers("/api/v1/registry-records/*/deregistration-request",
                                "/api/v1/registry-records/*/deregistration-request/**")
                        .hasAnyRole(EXTERNAL_SELF_SERVICE_ROLES)
                        // Справки за лица и дружества за попълване на формулярите за вписване. Справките за
                        // проекти на актове (strategy.bg, parliament.bg) остават за всеки влязъл.
                        .requestMatchers("/api/v1/registry-lookups/natural-person",
                                "/api/v1/registry-lookups/commercial-register")
                        .hasAnyRole(EXTERNAL_SELF_SERVICE_ROLES)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/registry-records/*/particulars")
                        .hasAnyRole(EXTERNAL_SELF_SERVICE_ROLES)
                        // Зарязване на собствена недовършена чернова (DRAFT) — ownership + DRAFT
                        // проверка в контролера/услугата (RegistryRecordController#discardDraft).
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/registry-records/*")
                        .hasAnyRole(EXTERNAL_SELF_SERVICE_ROLES)
                        // Издаване на удостоверение за собствена партида — изрично само
                        // INTEREST_REPRESENTATIVE (не целия EXTERNAL_SELF_SERVICE_ROLES набор,
                        // изрично решение при дизайна — виж spec 2026-08-20).
                        .requestMatchers(HttpMethod.POST, "/api/v1/registry-records/*/certificate")
                        .hasRole("INTEREST_REPRESENTATIVE")
                        .requestMatchers("/api/v1/registry-records/*/certificate/pdf")
                        .hasRole("INTEREST_REPRESENTATIVE")
                        .requestMatchers(HttpMethod.GET, "/api/v1/registry-records/*").authenticated()

                        // --- Вписване на срещи (част 2, М04) — само институционалната страна по чл. 5
                        // (протокол на срещата е нейно задължение, не на представителя на интереси).
                        // Оттегляне НЕ е позволено (само корекция в 3-дневния прозорец) — няма DELETE рут. ---
                        .requestMatchers(HttpMethod.POST, "/api/v1/meetings", "/api/v1/meetings/*/amend")
                        .hasAnyRole(MEETING_WRITE_ROLES)
                        .requestMatchers(HttpMethod.GET, "/api/v1/meetings/**").authenticated()

                        // --- Диагностика на сесията ---
                        .requestMatchers("/api/v1/auth/me").authenticated()

                        // Всеки друг /api/** път е "fail closed" по подразбиране (нов ендпойнт без
                        // изрично правило по-горе изисква вход, не остава случайно публичен).
                        .requestMatchers("/api/**").authenticated()

                        // --- Обвивката на публичния React фронтенд (trbg-web-public), вграден
                        // като статични ресурси в тази jar — виж SpaController и
                        // scripts/build-frontend.sh. Самата HTML/JS обвивка е публична за всеки
                        // браузър (SPA стандарт); реалната защита е горе, на ниво /api/**. ---
                        .requestMatchers(HttpMethod.GET, "/**").permitAll()
                        // F5 и наблюдението проверяват портала и с HEAD / — без това правило получават 401.
                        .requestMatchers(HttpMethod.HEAD, "/**").permitAll())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        if (eauthSamlEnabled) {
            http.saml2Login(saml2 -> saml2
                    .authenticationManager(new ProviderManager(new EauthAuthenticationProvider()))
                    .authenticationRequestResolver(eauthAuthenticationRequestResolver.getObject())
                    .successHandler(eauthSamlSuccessHandler)
                    .failureHandler(eauthSamlFailureHandler));
            http.saml2Metadata(Customizer.withDefaults());
        }
        return http.build();
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // По подразбиране (виж application.yml) само локалните Vite dev origin-и
        // http://localhost:5173/5174. Зад обратния прокси (ADR-0003) всичко е
        // same-origin → TRBG_WEB_ALLOWED_ORIGINS= (празно). LAN достъп до dev
        // сървъра (http://192.168.x.x:5173) изисква изрично TRBG_WEB_ALLOWED_ORIGINS
        // с този origin/pattern. allowedOriginPatterns (не setAllowedOrigins) —
        // за да работят "*" pattern-и, ако бъдат зададени.
        configuration.setAllowedOriginPatterns(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // Само /api/** — не /**: SAML ACS-ът (/login/saml2/sso/eauth) получава cross-site form POST от
        // еАвт с Origin: https://eauth-test.egov.bg (или Origin: null след redirect), а CORS филтърът
        // иначе го отхвърля с 403 още преди SAML филтъра. CORS пази само браузърните fetch към API-то.
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
