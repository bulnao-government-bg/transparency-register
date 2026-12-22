package bg.bulnao.trbg.m08.adapter.in.security.saml;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.saml2.provider.service.authentication.AbstractSaml2AuthenticationRequest;
import org.springframework.security.saml2.provider.service.web.Saml2AuthenticationRequestRepository;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Пази изпратения AuthnRequest в паметта по неговото {@code ID}, а не в HTTP сесия (подразбиращото
 * се {@code HttpSessionSaml2AuthenticationRequestRepository}). ACS е cross-site form POST от еАвт —
 * сесийната бисквитка не стига до него (SameSite, F5/proxy), Spring не намира заявката и отказва с
 * {@code invalid_in_response_to}. Търсим по {@code InResponseTo} от самия {@code SAMLResponse}; Spring
 * после валидира, че отговорът е подписан и че {@code InResponseTo} съвпада — тук ключът не се довервява.
 * {@code .saml2Login()} взима bean от този тип автоматично.
 *
 * <p>ponytail: in-memory, един JVM инстанс (като {@link EauthOneTimeCodeStore}) и без горна граница на
 * размера — nginx {@code limit_req} ограничава колко AuthnRequest-а могат да се насъбрат за TTL-а;
 * при >1 инстанс или нужда от твърд лимит — споделен store.
 */
@Component
public class EauthInMemoryAuthenticationRequestRepository
        implements Saml2AuthenticationRequestRepository<AbstractSaml2AuthenticationRequest> {

    /** Колкото потребителят може да се задържи при еАвт (вход/КЕП) преди да се върне към ACS. */
    private static final Duration TTL = Duration.ofMinutes(10);
    /** Атрибут на ACS заявката, в който {@link #loadAuthenticationRequest} оставя state-а на този вход. */
    public static final String STATE_ATTRIBUTE = EauthInMemoryAuthenticationRequestRepository.class.getName() + ".state";
    private static final int MAX_STATE_LENGTH = 128;
    private static final Pattern IN_RESPONSE_TO =
            Pattern.compile("<(?:[\\w.-]+:)?Response\\b[^>]*?\\bInResponseTo=\"([^\"]+)\"");

    private final Map<String, Entry> byRequestId = new ConcurrentHashMap<>();

    @Override
    public void saveAuthenticationRequest(AbstractSaml2AuthenticationRequest authenticationRequest,
                                          HttpServletRequest request, HttpServletResponse response) {
        purgeExpired();
        byRequestId.put(authenticationRequest.getId(),
                new Entry(authenticationRequest, Instant.now().plus(TTL), clientState(request)));
    }

    @Override
    public AbstractSaml2AuthenticationRequest loadAuthenticationRequest(HttpServletRequest request) {
        String id = inResponseTo(request);
        Entry entry = id == null ? null : byRequestId.get(id);
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            return null;
        }
        // Към success handler-а: ACS изтрива записа преди той да се изпълни, а state-ът трябва да стигне до него.
        if (entry.state() != null) {
            request.setAttribute(STATE_ATTRIBUTE, entry.state());
        }
        return entry.request();
    }

    /**
     * {@code state} е случаен nonce, който SPA-то държи в {@code sessionStorage} и подава при старта на входа
     * ({@code /saml2/authenticate/eauth?state=...}). Хранилището не е вързано за браузъра (няма сесия/бисквитка),
     * затова без него нападател би могъл да прати СВОЯ подписан отговор на чужд браузър (login CSRF);
     * с него полученият код е използваем само от браузъра, който притежава nonce-а (виж
     * {@link EauthOneTimeCodeStore#consume}). Невалиден/дълъг state се игнорира → обменът после се проваля.
     */
    private static String clientState(HttpServletRequest request) {
        String state = request.getParameter("state");
        return state != null && !state.isBlank() && state.length() <= MAX_STATE_LENGTH ? state : null;
    }

    /** Еднократно — след успешен или неуспешен ACS същият AuthnRequest не може да се използва пак. */
    @Override
    public AbstractSaml2AuthenticationRequest removeAuthenticationRequest(HttpServletRequest request,
                                                                          HttpServletResponse response) {
        String id = inResponseTo(request);
        Entry entry = id == null ? null : byRequestId.remove(id);
        return entry == null || entry.expiresAt().isBefore(Instant.now()) ? null : entry.request();
    }

    private static String inResponseTo(HttpServletRequest request) {
        String samlResponse = request.getParameter("SAMLResponse");
        if (samlResponse == null || samlResponse.isBlank()) {
            return null;
        }
        try {
            String xml = new String(Base64.getMimeDecoder().decode(samlResponse), StandardCharsets.UTF_8);
            Matcher matcher = IN_RESPONSE_TO.matcher(xml);
            return matcher.find() ? matcher.group(1) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        byRequestId.values().removeIf(entry -> entry.expiresAt().isBefore(now));
    }

    private record Entry(AbstractSaml2AuthenticationRequest request, Instant expiresAt, String state) {
    }
}
