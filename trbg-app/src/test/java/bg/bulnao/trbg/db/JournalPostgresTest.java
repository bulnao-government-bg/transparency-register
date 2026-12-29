package bg.bulnao.trbg.db;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.HashChain;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import bg.bulnao.trbg.m12.port.out.JournalRecordRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Журналът срещу реален Postgres: веригата не се разклонява, когато втора транзакция пише по
 * същия агрегат преди commit на първата, а проверката на целостта издържа закръглянето на
 * печата до микросекунди. Иска реален Postgres (виж {@link FlywayMigrationsTest}):
 * {@code mvn -pl trbg-app -am test -Dtest=JournalPostgresTest
 * -Dsurefire.failIfNoSpecifiedTests=false -Dtrbg.test.pg-url=jdbc:postgresql://localhost:55432/postgres}
 */
@EnabledIfSystemProperty(named = "trbg.test.pg-url", matches = ".*//(localhost|127\\.0\\.0\\.1).*")
@SpringBootTest(properties = {"trbg.jwt.secret=journal-concurrency-test-only-secret-0123456789", "trbg.eauth.mode=mock"})
class JournalPostgresTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("trbg.test.pg-url"));
        registry.add("spring.datasource.username", () -> System.getProperty("trbg.test.pg-user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("trbg.test.pg-password", "test"));
    }

    @Autowired AppendJournalEntry journal;
    @Autowired ReadJournal readJournal;
    @Autowired JournalRecordRepository repository;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void a_second_writer_waits_for_the_first_transaction_to_commit() throws Exception {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        CountDownLatch firstAppended = new CountDownLatch(1);

        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> transaction.executeWithoutResult(status -> {
            journal.append(event(aggregate), "{}");
            firstAppended.countDown();
            pause(); // външната транзакция още работи след append
        }));
        assertThat(firstAppended.await(10, TimeUnit.SECONDS)).isTrue();
        journal.append(event(aggregate), "{}");
        first.get(10, TimeUnit.SECONDS);

        List<JournalRecord> chain = readJournal.readChain(aggregate);
        assertThat(chain).hasSize(2);
        assertThat(chain.get(0).previousHash()).isNull();
        assertThat(chain.get(1).previousHash()).isEqualTo(chain.get(0).hash());
    }

    @Test
    void the_payload_is_stored_byte_for_byte() {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        // ред на ключовете и липса на интервали, които jsonb би пренаредил
        String payload = "{\"source\":\"CIVIL_REGISTRY\",\"queryKey\":\"1\",\"b\":{\"zz\":1.50,\"a\":\"Ще\"}}";
        journal.append(event(aggregate), payload);

        assertThat(readJournal.readChain(aggregate).get(0).payloadJson()).isEqualTo(payload);
        assertThat(readJournal.verifyIntegrity(aggregate)).isTrue();
    }

    @Test
    void a_new_record_survives_the_round_trip() {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        journal.append(event(aggregate), "{}");

        assertThat(readJournal.verifyIntegrity(aggregate)).isTrue();
    }

    /** Хешът е върху записаните стойности: и трите вида извършител трябва да се прочетат обратно същите. */
    @Test
    void every_kind_of_actor_survives_the_round_trip() {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        for (Actor actor : new Actor[]{new Actor.Person("1234567890", Actor.Role.ADMINISTRATOR),
                new Actor.InstitutionSystem("1000"), Actor.AutomatedSystem.TRBG}) {
            journal.append(event(aggregate, actor), "{}");
        }
        assertThat(readJournal.verifyIntegrity(aggregate)).isTrue();
    }

    /** Старият път на запис: хеш върху наносекунди, колоната сама закръгля. Границите на остатъка. */
    @ParameterizedTest
    @ValueSource(ints = {1, 100, 499, 500, 501, 700, 999, 123_456_499, 123_456_500, 999_999_499, 999_999_500, 999_999_999})
    void a_legacy_record_rounded_by_the_database_is_intact(int nanos) {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        Instant sealed = Instant.parse("2026-01-01T10:00:00Z").plusNanos(nanos);
        String hash = HashChain.computeHash(null, aggregate.toString(), "Legacy", "{}", sealed);
        repository.save(JournalRecord.restore(UUID.randomUUID(), aggregate, "Legacy", "{}",
                Actor.AutomatedSystem.TRBG, sealed, QualifiedTimestamp.mock(sealed), null, hash));

        assertThat(repository.findChain(aggregate).get(0).qualifiedTimestamp().timestamp().getNano() % 1000).isZero();
        assertThat(readJournal.verifyIntegrity(aggregate)).isTrue();
    }

    private static void pause() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static DomainEvent event(RegistryIdentifier aggregate) {
        return event(aggregate, Actor.AutomatedSystem.TRBG);
    }

    private static DomainEvent event(RegistryIdentifier aggregate, Actor actor) {
        UUID eventId = UUID.randomUUID();
        return new DomainEvent() {
            @Override public UUID eventId() { return eventId; }
            @Override public RegistryIdentifier aggregateId() { return aggregate; }
            @Override public Instant occurredAt() { return Instant.now(); }
            @Override public Actor actor() { return actor; }
            @Override public String eventType() { return "JournalConcurrencyTestEvent"; }
        };
    }
}
