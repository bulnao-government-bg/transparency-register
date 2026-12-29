package bg.bulnao.trbg.db;

import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.port.out.PartnerApiClientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Целевият UPDATE на партньорския ключ срещу реален Postgres (пускане — виж {@link JournalPostgresTest}). */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=partner-key-test-only-secret-0123456789abc", "trbg.eauth.mode=mock"})
class PartnerKeyPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired PartnerApiClientRepository repository;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void usage_is_recorded_only_for_the_still_current_active_key() {
        PartnerApiClient client = repository.save(PartnerApiClient.provision(
                "T" + UUID.randomUUID().toString().substring(0, 8), "hash-1", "test", Instant.now()));

        assertThat(recordUsage(client, "hash-0")).isFalse();
        assertThat(recordUsage(client, "hash-1")).isTrue();
        assertThat(repository.findByClientId(client.clientId()).orElseThrow().lastUsedAt()).isPresent();

        repository.save(client.withActive(false));
        assertThat(recordUsage(client, "hash-1")).isFalse();
        assertThat(repository.findByClientId(client.clientId()).orElseThrow().active()).isFalse();
    }

    private boolean recordUsage(PartnerApiClient client, String secretHash) {
        return new TransactionTemplate(transactionManager)
                .execute(status -> repository.recordUsage(client.id(), secretHash, Instant.now()));
    }
}
