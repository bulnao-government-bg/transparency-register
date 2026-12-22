package bg.bulnao.trbg.m08.adapter.in.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Издаване/валидиране на JWT сесийни токени за UserAccount (след еАвт/КЕП вход, виж описанието на
 * модула в pom.xml). 30-мин прозорец на неактивност с подновяване при активност и таван 8 ч.
 * Ключът се чете от environment/конфигурация ({@code TRBG_JWT_SECRET}), с dev
 * стойност по подразбиране — НЕ подходяща за производствена употреба.
 */
@Component
public class JwtService {

    /** Потребителският токен живее само толкова — това Е прозорецът на неактивност: фронтендът го
     * подновява (POST /api/v1/auth/refresh) само при реална активност на потребителя, не от фонови
     * заявки, така че без активност сесията изтича сама след 30 мин. */
    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    /** Абсолютен таван от момента на самия вход (claim {@code at}) — подновяванията не го надхвърлят. */
    private static final Duration MAX_SESSION = Duration.ofHours(8);
    /** Служебен токен (издаден след проверка на клиентския КЕП сертификат) — същият прозорец; виж CertAuthController. */
    private static final Duration BACKOFFICE_TOKEN_TTL = Duration.ofMinutes(30);
    /** Партньорски (client-credentials) токен — кратък, партньорът го подновява при изтичане. */
    private static final Duration CLIENT_TOKEN_TTL = Duration.ofMinutes(10);
    /** claim {@code tu} ("token use") — разграничава партньорски токен от потребителски. */
    public static final String TOKEN_USE_PARTNER = "partner";
    /** claim {@code tu} на служебен (КЕП) токен — НЕ се подновява през {@link #refresh}: фиксираните 30 мин са
     * умишлени (ADR-0003), за да се повтаря проверката на клиентския сертификат от шлюза. */
    public static final String TOKEN_USE_BACKOFFICE = "backoffice";

    /** Стойността по подразбиране от предишни версии — отказваме старт с нея. */
    static final String INSECURE_DEFAULT_SECRET = "dev-only-insecure-secret-key-change-me-before-production-32b";

    private final SecretKey key;

    public JwtService(@Value("${trbg.jwt.secret:}") String secret) {
        // Fail-fast: нито празен/липсващ ключ, нито старата dev стойност по подразбиране, нито
        // под 32 байта (HS256 минимум) — иначе издадените токени са тривиални за подправяне.
        // Важи за ВСИЧКИ профили (профилът `prod` още не е стартируем — виж docs/PROJECT_STATUS.md).
        if (secret == null || secret.isBlank() || secret.equals(INSECURE_DEFAULT_SECRET)) {
            throw new IllegalStateException(
                    "trbg.jwt.secret не е зададен (или е старата dev стойност). Задайте TRBG_JWT_SECRET "
                    + "с поне 32 байта случаен ключ преди старт.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(UUID accountId, String username, String role) {
        return issue(accountId, username, role, TOKEN_TTL);
    }

    /** Служебен токен след проверка на КЕП сертификата — кратък TTL ({@link #BACKOFFICE_TOKEN_TTL}). */
    public String issueBackOffice(UUID accountId, String username, String role) {
        return issue(accountId, username, role, BACKOFFICE_TOKEN_TTL, Instant.now(), TOKEN_USE_BACKOFFICE);
    }

    private String issue(UUID accountId, String username, String role, Duration ttl) {
        return issue(accountId, username, role, ttl, Instant.now(), null);
    }

    private String issue(UUID accountId, String username, String role, Duration ttl, Instant authTime,
                         String tokenUse) {
        Instant now = Instant.now();
        Instant expiry = now.plus(ttl);
        Instant hardLimit = authTime.plus(MAX_SESSION);
        return Jwts.builder()
                .subject(username)
                .claim("accountId", accountId.toString())
                .claim("role", role)
                .claim("at", authTime.getEpochSecond())
                .claim("tu", tokenUse)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry.isBefore(hardLimit) ? expiry : hardLimit))
                .signWith(key)
                .compact();
    }

    /**
     * Подновява ВАЛИДЕН (неизтекъл) потребителски токен с нов 30-мин прозорец, без да надхвърля
     * {@link #MAX_SESSION} от оригиналния вход. {@link Optional#empty()} при достигнат таван.
     * Токени от преди {@code at} claim-а ползват {@code iat} като момент на вход.
     *
     * @throws io.jsonwebtoken.JwtException ако токенът е невалиден/изтекъл
     */
    public Optional<String> refresh(String token) {
        Claims claims = parse(token);
        if (claims.get("tu", String.class) != null) {
            // партньорски и служебни (КЕП) токени не се подновяват — само потребителските (еАвт)
            throw new JwtException("Този вид токен не се подновява.");
        }
        Number at = claims.get("at", Number.class);
        Instant authTime = at != null ? Instant.ofEpochSecond(at.longValue()) : claims.getIssuedAt().toInstant();
        if (!Instant.now().isBefore(authTime.plus(MAX_SESSION))) {
            return Optional.empty();
        }
        return Optional.of(issue(UUID.fromString(claims.get("accountId", String.class)), claims.getSubject(),
                claims.get("role", String.class), TOKEN_TTL, authTime, null));
    }

    /**
     * Партньорски токен (OAuth2 client-credentials) — subject = {@code clientId}, claim
     * {@code abc} = органът по чл. 5, claim {@code tu} = {@link #TOKEN_USE_PARTNER},
     * claim {@code scope} = {@code meetings:write}. Кратък TTL ({@link #CLIENT_TOKEN_TTL}).
     */
    public String issueClientToken(String clientId, String authorityBodyCode) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(clientId)
                .claim("abc", authorityBodyCode)
                .claim("tu", TOKEN_USE_PARTNER)
                .claim("scope", "meetings:write")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(CLIENT_TOKEN_TTL)))
                .signWith(key)
                .compact();
    }

    public long clientTokenTtlSeconds() {
        return CLIENT_TOKEN_TTL.toSeconds();
    }

    /** @throws io.jsonwebtoken.JwtException ако токенът е невалиден/изтекъл */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
