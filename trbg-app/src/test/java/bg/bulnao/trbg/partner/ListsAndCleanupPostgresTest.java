package bg.bulnao.trbg.partner;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.port.out.UserAccountRepository;
import bg.bulnao.trbg.m08.port.out.UserAccountSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Нощното чистене на партньорските заявки и списъкът на потребителите срещу реален Postgres. */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=lists-cleanup-test-only-secret-0123456789abc", "trbg.eauth.mode=mock"})
class ListsAndCleanupPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired PartnerRequestRepository requests;
    @Autowired PartnerIdempotency idempotency;
    @Autowired UserAccountRepository accounts;

    @Test
    void the_nightly_cleanup_deletes_only_requests_older_than_the_retention() {
        String client = "T" + UUID.randomUUID().toString().substring(0, 8);
        requests.save(PartnerRequestEntity.pending(client, "old", "h", null, Instant.now().minus(3, ChronoUnit.DAYS)));
        requests.save(PartnerRequestEntity.pending(client, "new", "h", null, Instant.now()));

        idempotency.purgeExpired();

        assertThat(requests.findByClientIdAndIdempotencyKey(client, "old")).isEmpty();
        assertThat(requests.findByClientIdAndIdempotencyKey(client, "new")).isPresent();
    }

    @Test
    void the_user_list_says_whether_there_is_an_order_and_the_order_itself_is_still_readable() {
        String id = UUID.randomUUID().toString().substring(0, 10);
        UserAccount account = accounts.save(UserAccount.requestApproval(id, Actor.Role.INSTITUTION_ADMIN, id, "Проба",
                "MEDIATION_COUNCIL", new byte[]{1, 2, 3}, "proba@example.bg"));

        UserAccountSummary row = accounts.findSummaries(RegistrationStatus.PENDING_APPROVAL).stream()
                .filter(s -> s.id().equals(account.id())).findFirst().orElseThrow();

        assertThat(row.hasAuthorizationOrder()).isTrue();
        assertThat(accounts.findSummaries(null)).filteredOn(s -> s.username().equals("admin"))
                .singleElement().satisfies(s -> assertThat(s.hasAuthorizationOrder()).isFalse());
        assertThat(accounts.findById(account.id()).orElseThrow().authorizationOrderDocument()).contains(new byte[]{1, 2, 3});
    }
}
