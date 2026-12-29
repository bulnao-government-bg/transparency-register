package bg.bulnao.trbg.db;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.RegixCallLogEntry;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m09.port.out.RegixCallLogPort;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Следата от RegiX справка остава и при отменено подаване (пускане — виж {@link JournalPostgresTest}). */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=regix-trace-test-only-secret-0123456789abc", "trbg.eauth.mode=mock"})
class RegixTracePostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired LookupRegistrySubject lookup;
    @Autowired RegixCallLogPort callLog;
    @Autowired ReadJournal readJournal;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void a_refused_submission_keeps_the_journal_and_call_log_trace() {
        RegistryIdentifier record = RegistryIdentifier.generate();
        String operation = "trace-" + UUID.randomUUID();
        LookupContext context = LookupContext.registration(record, record.asUuid().toString(), null);

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            callLog.record(new RegixCallLogEntry(operation, Instant.now(), 1, 200, "ERROR", "timeout",
                    "urn:test", "******", null, null));
            // две справки по един агрегат: втората не бива да чака заключването на първата
            lookup.checkPersonAlive("7501010010", "EGN", context, Actor.AutomatedSystem.TRBG);
            lookup.checkPersonAlive("7501010010", "EGN", context, Actor.AutomatedSystem.TRBG);
            throw new DomainException("отказано подаване");
        })).isInstanceOf(DomainException.class);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM regix_call_log WHERE operation = ?",
                Integer.class, operation)).isEqualTo(1);
        var chain = readJournal.readChain(record);
        assertThat(chain).hasSize(2);
        assertThat(chain.get(1).previousHash()).isEqualTo(chain.get(0).hash());
        assertThat(readJournal.verifyIntegrity(record)).isTrue();
    }
}
