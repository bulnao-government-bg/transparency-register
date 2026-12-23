package bg.bulnao.trbg.m12.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.HashChain;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.domain.LedgerIntegrityReport;
import bg.bulnao.trbg.m12.port.out.JournalRecordRepository;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Пряка проверка на {@link JournalService#verify()} след рефакторинга към една обща
 * заявка ({@code findAllOrderedByAggregateAndSequence}) вместо per-агрегат заявки — виж
 * код ревюто от 2026-09-05. */
class JournalServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    @Test
    void append_locks_the_chain_in_the_database_before_reading_its_head() {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        JournalRecordRepository repository = mock(JournalRecordRepository.class);
        TimestampAuthorityPort timestamps = mock(TimestampAuthorityPort.class);
        when(timestamps.issueTimestamp()).thenReturn(QualifiedTimestamp.mock(Instant.now()));

        new JournalService(repository, timestamps).append(event(aggregate), "{}");

        var order = inOrder(repository);
        order.verify(repository).lockChain(aggregate);
        order.verify(repository).findLatest(aggregate);
    }

    @Test
    void verify_reports_no_corruption_across_multiple_intact_aggregates() {
        RegistryIdentifier aggregateA = RegistryIdentifier.generate();
        RegistryIdentifier aggregateB = RegistryIdentifier.generate();

        JournalRecord a1 = record(aggregateA, null);
        JournalRecord a2 = record(aggregateA, a1.hash());
        JournalRecord b1 = record(aggregateB, null);

        JournalRecordRepository repository = mock(JournalRecordRepository.class);
        when(repository.findAllOrderedByAggregateAndSequence()).thenReturn(List.of(a1, a2, b1));
        JournalService service = new JournalService(repository, mock(TimestampAuthorityPort.class));

        LedgerIntegrityReport report = service.verify();

        assertThat(report.aggregatesChecked()).isEqualTo(2);
        assertThat(report.corruptedAggregateIds()).isEmpty();
    }

    @Test
    void verify_flags_only_the_aggregate_whose_chain_was_tampered() {
        RegistryIdentifier intact = RegistryIdentifier.generate();
        RegistryIdentifier tampered = RegistryIdentifier.generate();

        JournalRecord i1 = record(intact, null);
        JournalRecord i2 = record(intact, i1.hash());
        JournalRecord t1 = record(tampered, null);
        // Втори запис на "tampered" сочи грешен previousHash — разкъсана верига.
        JournalRecord t2 = record(tampered, "not-the-real-previous-hash");

        JournalRecordRepository repository = mock(JournalRecordRepository.class);
        when(repository.findAllOrderedByAggregateAndSequence()).thenReturn(List.of(i1, i2, t1, t2));
        JournalService service = new JournalService(repository, mock(TimestampAuthorityPort.class));

        LedgerIntegrityReport report = service.verify();

        assertThat(report.aggregatesChecked()).isEqualTo(2);
        assertThat(report.corruptedAggregateIds()).containsExactly(tampered);
    }

    /** Колоната е TIMESTAMPTZ — пази микросекунди; хешът трябва да е върху същата стойност. */
    @Test
    void a_new_record_is_sealed_with_the_precision_the_database_keeps() {
        JournalRecord record = JournalRecord.create(event(RegistryIdentifier.generate()), "{}",
                QualifiedTimestamp.mock(Instant.parse("2026-01-01T10:00:00.123456789Z")), null);

        assertThat(record.qualifiedTimestamp().timestamp()).isEqualTo(Instant.parse("2026-01-01T10:00:00.123456Z"));
    }

    @ParameterizedTest
    @CsvSource({
            "2026-01-01T10:00:00.123456123Z, 2026-01-01T10:00:00.123456Z",
            "2026-01-01T10:00:00.123456700Z, 2026-01-01T10:00:00.123457Z",
            "2026-01-01T10:00:00.123456500Z, 2026-01-01T10:00:00.123457Z",
            "2026-01-01T10:00:00.999999900Z, 2026-01-01T10:00:01Z"})
    void a_legacy_record_sealed_before_rounding_by_the_database_is_intact(String sealed, String stored) {
        assertThat(verifyOne(legacy(sealed, stored, "{}")).corruptedAggregateIds()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "2026-01-01T10:00:00.123457Z, {\"a\":1}",   // подменен payload
            "2026-01-01T10:00:00.123458Z, {}"})          // печат, преместен с 1 µs
    void a_tampered_legacy_record_is_still_flagged(String stored, String payload) {
        JournalRecord tampered = legacy("2026-01-01T10:00:00.123456700Z", stored, payload);

        assertThat(verifyOne(tampered).corruptedAggregateIds()).containsExactly(tampered.aggregateId());
    }

    @Test
    void changing_the_actor_or_the_event_time_of_a_record_is_flagged() {
        JournalRecord r = record(RegistryIdentifier.generate(), null);
        Actor other = new Actor.Person("admin", Actor.Role.ADMINISTRATOR);

        assertThat(verifyOne(stored(r, r.actor(), r.occurredAt())).intact()).isTrue();
        assertThat(verifyOne(stored(r, other, r.occurredAt())).intact()).isFalse();
        assertThat(verifyOne(stored(r, r.actor(), r.occurredAt().plusSeconds(1))).intact()).isFalse();
    }

    private static JournalRecord stored(JournalRecord r, Actor actor, Instant occurredAt) {
        return JournalRecord.restore(r.id(), r.aggregateId(), r.eventType(), r.payloadJson(), actor, occurredAt,
                r.qualifiedTimestamp(), r.previousHash(), r.hash());
    }

    /** Запис отпреди поправката: хеш върху пълната точност на {@code sealed} и payload "{}". */
    private static JournalRecord legacy(String sealed, String stored, String storedPayload) {
        RegistryIdentifier aggregate = RegistryIdentifier.generate();
        String hash = HashChain.computeHash(null, aggregate.toString(), "TestEvent", "{}", Instant.parse(sealed));
        return JournalRecord.restore(UUID.randomUUID(), aggregate, "TestEvent", storedPayload, ACTOR,
                Instant.now(), QualifiedTimestamp.mock(Instant.parse(stored)), null, hash);
    }

    private static LedgerIntegrityReport verifyOne(JournalRecord record) {
        JournalRecordRepository repository = mock(JournalRecordRepository.class);
        when(repository.findAllOrderedByAggregateAndSequence()).thenReturn(List.of(record));
        return new JournalService(repository, mock(TimestampAuthorityPort.class)).verify();
    }

    private static JournalRecord record(RegistryIdentifier aggregateId, String previousHash) {
        return JournalRecord.create(event(aggregateId), "{}", QualifiedTimestamp.mock(Instant.now()), previousHash);
    }

    private static DomainEvent event(RegistryIdentifier aggregateId) {
        return new DomainEvent() {
            @Override
            public UUID eventId() {
                return UUID.randomUUID();
            }

            @Override
            public RegistryIdentifier aggregateId() {
                return aggregateId;
            }

            @Override
            public Instant occurredAt() {
                return Instant.now();
            }

            @Override
            public Actor actor() {
                return ACTOR;
            }

            @Override
            public String eventType() {
                return "TestEvent";
            }
        };
    }
}
