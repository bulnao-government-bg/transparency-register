package bg.bulnao.trbg.m08.adapter.in.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final JwtService service = new JwtService(SECRET);

    @Test
    void issue_and_parse_round_trip_carries_username_and_role() {
        UUID accountId = UUID.randomUUID();
        String token = service.issue(accountId, "ivan", "INTEREST_REPRESENTATIVE");

        Claims claims = service.parse(token);

        assertThat(claims.getSubject()).isEqualTo("ivan");
        assertThat(claims.get("role", String.class)).isEqualTo("INTEREST_REPRESENTATIVE");
        assertThat(claims.get("accountId", String.class)).isEqualTo(accountId.toString());
    }

    @Test
    void parse_rejects_tampered_token() {
        String token = service.issue(UUID.randomUUID(), "ivan", "INTEREST_REPRESENTATIVE");
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
    }

    private static final String SECRET = "test-only-secret-key-at-least-32-bytes-long!!";

    /** Токен, "влязъл" преди {@code loggedInAgo}, още валиден 10 мин — както би дошъл към /refresh. */
    private static String tokenLoggedInAgo(Duration loggedInAgo) {
        Instant at = Instant.now().minus(loggedInAgo);
        return Jwts.builder().subject("ivan")
                .claim("accountId", UUID.randomUUID().toString()).claim("role", "INTEREST_REPRESENTATIVE")
                .claim("at", at.getEpochSecond())
                .issuedAt(Date.from(Instant.now().minusSeconds(60)))
                .expiration(Date.from(Instant.now().plus(Duration.ofMinutes(10))))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void issued_user_token_lives_30_minutes() {
        Claims claims = service.parse(service.issue(UUID.randomUUID(), "ivan", "INTEREST_REPRESENTATIVE"));

        long minutes = Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()).toMinutes();
        assertThat(minutes).isEqualTo(30);
    }

    @Test
    void refresh_extends_by_30_minutes_and_keeps_identity_and_login_time() {
        String original = service.issue(UUID.randomUUID(), "ivan", "INTEREST_REPRESENTATIVE");

        Claims refreshed = service.parse(service.refresh(original).orElseThrow());

        assertThat(refreshed.getSubject()).isEqualTo("ivan");
        assertThat(refreshed.get("role", String.class)).isEqualTo("INTEREST_REPRESENTATIVE");
        assertThat(refreshed.get("at", Number.class)).isEqualTo(service.parse(original).get("at", Number.class));
        assertThat(Duration.between(Instant.now(), refreshed.getExpiration().toInstant()).toMinutes()).isGreaterThanOrEqualTo(29);
    }

    @Test
    void refresh_never_goes_past_8h_from_login() {
        // влязъл преди 7ч45м → подновяването не може да надхвърли 8ч от входа, т.е. най-много ~15 мин напред
        Claims refreshed = service.parse(service.refresh(tokenLoggedInAgo(Duration.ofMinutes(7 * 60 + 45))).orElseThrow());

        assertThat(Duration.between(Instant.now(), refreshed.getExpiration().toInstant()).toMinutes()).isLessThanOrEqualTo(15);
    }

    @Test
    void refresh_is_refused_after_8h_from_login() {
        assertThat(service.refresh(tokenLoggedInAgo(Duration.ofHours(9)))).isEmpty();
    }

    @Test
    void refresh_rejects_backoffice_cert_tokens_so_they_cannot_outlive_30_minutes() {
        String backoffice = service.issueBackOffice(UUID.randomUUID(), "admin", "ADMINISTRATOR");

        assertThat(service.parse(backoffice).get("tu", String.class)).isEqualTo(JwtService.TOKEN_USE_BACKOFFICE);
        assertThatThrownBy(() -> service.refresh(backoffice)).isInstanceOf(JwtException.class);
    }

    @Test
    void refresh_rejects_partner_tokens() {
        String partner = service.issueClientToken("client-1", "BG123");

        assertThatThrownBy(() -> service.refresh(partner)).isInstanceOf(JwtException.class);
    }

    @Test
    void constructor_rejects_missing_blank_or_default_secret() {
        assertThatThrownBy(() -> new JwtService(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("   ")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(JwtService.INSECURE_DEFAULT_SECRET))
                .isInstanceOf(IllegalStateException.class);
    }
}
