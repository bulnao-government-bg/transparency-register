package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.m08.application.EauthSignupService.ResolvedName;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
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
 * Билет за регистрация: еАвт е доказал самоличността, но няма акаунт — сървърът пази доказаната самоличност
 * тук, а SPA-то държи само непрозрачния билет. Регистрацията НЕ приема ЕГН/имена от клиента — вземат се оттук,
 * иначе всеки би могъл да регистрира чужд ЕГН. Вързан е за {@code state} на браузъра, започнал входа (виж
 * {@link EauthOneTimeCodeStore}); {@link #find} не го изгаря (потребителят попълва формуляр и може да сгреши),
 * билетът е 122-битов случаен идентификатор и не може да се налучква, а {@link #remove} се вика след успех.
 *
 * <p>ponytail: in-memory, един JVM инстанс, TTL 15 мин (време за формуляра и качване на заповед) — както
 * {@link EauthOneTimeCodeStore}; при повече инстанси е нужен споделен store.
 */
@Component
public class EauthSignupTicketStore {

    private static final Duration TTL = Duration.ofMinutes(15);

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();

    public String issue(VerifiedIdentity identity, String state) {
        purgeExpired();
        String id = UUID.randomUUID().toString();
        tickets.put(id, new Ticket(id, identity, state, Instant.now().plus(TTL)));
        return id;
    }

    public Optional<Ticket> find(String ticketId, String state) {
        Ticket ticket = ticketId == null ? null : tickets.get(ticketId);
        if (ticket == null || ticket.expiresAt().isBefore(Instant.now()) || !stateMatches(ticket.state(), state)) {
            return Optional.empty();
        }
        return Optional.of(ticket);
    }

    public void remove(String ticketId) {
        tickets.remove(ticketId);
    }

    private void purgeExpired() {
        Instant now = Instant.now();
        tickets.values().removeIf(t -> t.expiresAt().isBefore(now));
    }

    private static boolean stateMatches(String expected, String actual) {
        return expected != null && actual != null
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    /** {@code resolved} — имената, определени еднократно при първото показване (RegiX или резервно от еАвт),
     * за да е едно и също името, което потребителят вижда и което се записва. */
    public static final class Ticket {
        private final String id;
        private final VerifiedIdentity identity;
        private final String state;
        private final Instant expiresAt;
        private volatile ResolvedName resolved;

        Ticket(String id, VerifiedIdentity identity, String state, Instant expiresAt) {
            this.id = id;
            this.identity = identity;
            this.state = state;
            this.expiresAt = expiresAt;
        }

        public String id() { return id; }
        public VerifiedIdentity identity() { return identity; }
        String state() { return state; }
        Instant expiresAt() { return expiresAt; }
        public ResolvedName resolved() { return resolved; }
        public void resolved(ResolvedName resolved) { this.resolved = resolved; }
    }
}
