package bg.bulnao.trbg.m08.adapter.in.security.saml;


import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Еднократен, кратко-живеещ код за размяна на JWT след SAML2 ACS redirect. еАвт POST-ва
 * подписания SAMLResponse към ACS-а на backend-a през браузъра (не AJAX) — ACS хендлърът
 * ({@code EauthSamlAuthenticationSuccessHandler}) не иска да пренасочва браузъра с готовия JWT
 * директно в URL-а (остава в browser history/referrer), затова връща само този код; SPA-то
 * веднага го обменя за реалния JWT ({@code AuthController#exchangeSamlCode}).
 *
 * <p>ponytail: in-memory, за ЕДИН JVM инстанс — при хоризонтално мащабиране (>1 инстанс на
 * trbg-app зад load balancer) размяната ще пропада за част от заявките, ако попаднат на друг
 * инстанс от този, който е обработил ACS-а. Нужен е споделен store (напр. Postgres таблица с
 * TTL), преди да се вдигне повече от 1 инстанс.
 */
@Component
public class EauthOneTimeCodeStore {

    private static final Duration TTL = Duration.ofSeconds(60);

    private final Map<String, Entry> codes = new ConcurrentHashMap<>();

    /** @param state nonce на браузъра, започнал входа (виж {@link EauthInMemoryAuthenticationRequestRepository}) —
     *               кодът се разменя само с него. */
    public String store(EauthExchangeResult result, String state) {
        purgeExpired();
        String code = UUID.randomUUID().toString();
        codes.put(code, new Entry(result, Instant.now().plus(TTL), state));
        return code;
    }

    /** Еднократно — кодът се маха от store-а независимо дали е валиден или state-ът съвпада, за да не може да се
     * използва повторно (и за да не се налучква state-ът с повече опити). Без съвпадащ state (напр. код, подхвърлен
     * на чужд браузър — login CSRF) размяната се отказва. */
    public Optional<EauthExchangeResult> consume(String code, String state) {
        Entry entry = codes.remove(code);
        if (entry == null || entry.expiresAt().isBefore(Instant.now()) || !stateMatches(entry.state(), state)) {
            return Optional.empty();
        }
        return Optional.of(entry.result());
    }

    private static boolean stateMatches(String expected, String actual) {
        return expected != null && actual != null
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        codes.values().removeIf(entry -> entry.expiresAt().isBefore(now));
    }

    private record Entry(EauthExchangeResult result, Instant expiresAt, String state) {
    }
}
