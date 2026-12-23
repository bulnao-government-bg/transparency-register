package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.port.in.ManagePartnerApiClient.IssuedCredentials;
import bg.bulnao.trbg.m08.port.out.PartnerApiClientRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PartnerApiClientServiceTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final InMemoryRepo repo = new InMemoryRepo();
    private final PartnerApiClientService service =
            new PartnerApiClientService(repo, encoder, org.mockito.Mockito.mock(AppendJournalEntry.class));
    private static final Actor TEST_ACTOR = new Actor.Person("0000000000", Actor.Role.ADMINISTRATOR);

    @Test
    void create_returns_plain_secret_once_and_stores_only_the_hash() {
        IssuedCredentials issued = service.create("0500", "8503229879", TEST_ACTOR);

        assertThat(issued.clientSecret()).isNotBlank();
        assertThat(issued.authorityBodyCode()).isEqualTo("0500");
        PartnerApiClient stored = repo.findByClientId(issued.clientId()).orElseThrow();
        assertThat(stored.secretHash()).isNotEqualTo(issued.clientSecret());
        assertThat(encoder.matches(issued.clientSecret(), stored.secretHash())).isTrue();
    }

    @Test
    void create_rejects_second_client_for_same_institution() {
        service.create("0500", "admin", TEST_ACTOR);
        assertThatThrownBy(() -> service.create("0500", "admin", TEST_ACTOR)).isInstanceOf(DomainException.class);
    }

    @Test
    void authenticate_succeeds_only_with_matching_secret_and_active_client() {
        IssuedCredentials issued = service.create("0500", "admin", TEST_ACTOR);

        assertThat(service.authenticate(issued.clientId(), issued.clientSecret())).contains("0500");
        assertThat(service.authenticate(issued.clientId(), "wrong")).isEmpty();

        service.setActive("0500", false, TEST_ACTOR);
        assertThat(service.authenticate(issued.clientId(), issued.clientSecret())).isEmpty();
    }

    @Test
    void authenticate_marks_last_used_at() {
        IssuedCredentials issued = service.create("0500", "admin", TEST_ACTOR);
        assertThat(repo.findByClientId(issued.clientId()).orElseThrow().lastUsedAt()).isEmpty();

        service.authenticate(issued.clientId(), issued.clientSecret());

        assertThat(repo.findByClientId(issued.clientId()).orElseThrow().lastUsedAt()).isPresent();
    }

    @Test
    void rotate_secret_invalidates_the_previous_one() {
        IssuedCredentials first = service.create("0500", "admin", TEST_ACTOR);
        IssuedCredentials second = service.rotateSecret("0500", TEST_ACTOR);

        assertThat(second.clientId()).isEqualTo(first.clientId());
        assertThat(service.authenticate(first.clientId(), first.clientSecret())).isEmpty();
        assertThat(service.authenticate(first.clientId(), second.clientSecret())).contains("0500");
    }

    @Test
    void after_an_administrator_blocks_the_client_reactivation_needs_a_new_secret() {
        IssuedCredentials issued = service.create("0500", "admin", TEST_ACTOR);

        service.deactivateByClientId(issued.clientId(), TEST_ACTOR);
        service.setActive("0500", true, TEST_ACTOR);

        assertThat(service.authenticate(issued.clientId(), issued.clientSecret())).isEmpty();
        assertThat(service.authenticate(issued.clientId(), service.rotateSecret("0500", TEST_ACTOR).clientSecret()))
                .contains("0500");
    }

    @Test
    void a_key_deactivated_while_the_secret_is_being_checked_stays_deactivated() {
        IssuedCredentials issued = service.create("0500", "admin", TEST_ACTOR);

        Optional<String> token = authenticateWhile(() -> service.setActive("0500", false, TEST_ACTOR), issued);

        assertThat(token).isEmpty();
        assertThat(repo.findByClientId(issued.clientId()).orElseThrow().active()).isFalse();
    }

    @Test
    void a_secret_rotated_while_it_is_being_checked_stays_rotated() {
        IssuedCredentials issued = service.create("0500", "admin", TEST_ACTOR);
        IssuedCredentials[] rotated = new IssuedCredentials[1];

        Optional<String> token = authenticateWhile(() -> rotated[0] = service.rotateSecret("0500", TEST_ACTOR), issued);

        assertThat(token).isEmpty();
        assertThat(encoder.matches(rotated[0].clientSecret(),
                repo.findByClientId(issued.clientId()).orElseThrow().secretHash())).isTrue();
    }

    /** Автентикация, по време на чиято (бавна) bcrypt проверка администраторът прави {@code adminAction}. */
    private Optional<String> authenticateWhile(Runnable adminAction, IssuedCredentials issued) {
        PasswordEncoder interrupted = new BCryptPasswordEncoder() {
            @Override
            protected boolean matchesNonNull(String raw, String hash) {
                adminAction.run();
                return super.matchesNonNull(raw, hash);
            }
        };
        return new PartnerApiClientService(repo, interrupted, org.mockito.Mockito.mock(AppendJournalEntry.class))
                .authenticate(issued.clientId(), issued.clientSecret());
    }

    private static final class InMemoryRepo implements PartnerApiClientRepository {
        private final Map<String, PartnerApiClient> byClientId = new HashMap<>();

        @Override
        public PartnerApiClient save(PartnerApiClient client) {
            byClientId.put(client.clientId(), client);
            return client;
        }

        @Override
        public Optional<PartnerApiClient> findByClientId(String clientId) {
            return Optional.ofNullable(byClientId.get(clientId));
        }

        @Override
        public Optional<PartnerApiClient> findByAuthorityBodyCode(String authorityBodyCode) {
            return byClientId.values().stream()
                    .filter(c -> c.authorityBodyCode().equals(authorityBodyCode)).findFirst();
        }

        @Override
        public List<PartnerApiClient> findAll() {
            return List.copyOf(byClientId.values());
        }

        @Override
        public boolean recordUsage(UUID id, String secretHash, Instant at) {
            Optional<PartnerApiClient> current = byClientId.values().stream()
                    .filter(c -> c.id().equals(id) && c.active() && c.secretHash().equals(secretHash)).findFirst();
            current.ifPresent(c -> save(PartnerApiClient.restore(c.id(), c.clientId(), c.secretHash(),
                    c.authorityBodyCode(), true, c.createdAt(), c.createdBy(), c.secretRotatedAt(), Optional.of(at))));
            return current.isPresent();
        }
    }
}
