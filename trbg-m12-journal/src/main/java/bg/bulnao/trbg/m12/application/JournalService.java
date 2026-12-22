package bg.bulnao.trbg.m12.application;

import bg.bulnao.trbg.kernel.DomainEvent;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.domain.JournalSearchCriteria;
import bg.bulnao.trbg.m12.domain.JournalSearchPage;
import bg.bulnao.trbg.m12.domain.LedgerIntegrityReport;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import bg.bulnao.trbg.m12.port.in.SearchJournal;
import bg.bulnao.trbg.m12.port.in.VerifyLedgerIntegrity;
import bg.bulnao.trbg.m12.port.out.JournalRecordRepository;
import bg.bulnao.trbg.m12.port.out.TimestampAuthorityPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Реализация на М12: единствената точка, през която се създават и четат
 * журнални записи. Тук е единственото място в Системата, което Spring-специфичните
 * анотации се допускат в комбинация с домейн логика — самата хеш-верига и модел
 * ({@link JournalRecord}, {@link bg.bulnao.trbg.m12.domain.HashChain}) остават чисти.
 */
@Service
public class JournalService implements AppendJournalEntry, ReadJournal, SearchJournal, VerifyLedgerIntegrity {

    private final JournalRecordRepository repository;
    private final TimestampAuthorityPort timestampAuthorityPort;

    public JournalService(JournalRecordRepository repository, TimestampAuthorityPort timestampAuthorityPort) {
        this.repository = repository;
        this.timestampAuthorityPort = timestampAuthorityPort;
    }

    /**
     * "Прочети последния хеш, после пиши" е атомарно само ако заключването държи до commit на
     * (често външната) транзакция — затова е advisory lock в базата, не {@code synchronized}.
     * V40 (UNIQUE constraint) отпадна заради историческо разклонение на живия деплоймънт.
     */
    // ponytail: транзакция, която журналира в няколко агрегата, ги заключва в реда на писане;
    // две с обратен ред водят до deadlock — Postgres прекъсва едната и тя се повтаря от
    // потребителя. Ако се появи на практика: записвайте журнала накрая, подреден по агрегат.
    @Override
    @Transactional
    public JournalRecord append(DomainEvent event, String payloadJson) {
        RegistryIdentifier aggregateId = event.aggregateId();
        repository.lockChain(aggregateId);
        String previousHash = repository.findLatest(aggregateId)
                .map(JournalRecord::hash)
                .orElse(null);

        QualifiedTimestamp timestamp = timestampAuthorityPort.issueTimestamp();

        JournalRecord record = JournalRecord.create(event, payloadJson, timestamp, previousHash);
        repository.save(record);
        return record;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockChain(RegistryIdentifier aggregateId) {
        repository.lockChain(aggregateId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<JournalRecord> readChain(RegistryIdentifier aggregateId) {
        return repository.findChain(aggregateId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<JournalRecord> findByEventTypesAndOccurredAtBetween(List<String> eventTypes, Instant from, Instant to) {
        return repository.findByEventTypesAndOccurredAtBetween(eventTypes, from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean verifyIntegrity(RegistryIdentifier aggregateId) {
        return isChainIntact(repository.findChain(aggregateId));
    }

    private static boolean isChainIntact(List<JournalRecord> chain) {
        String expectedPreviousHash = null;
        for (JournalRecord record : chain) {
            if (!Objects.equals(record.previousHash(), expectedPreviousHash)) {
                return false;
            }
            if (!record.isHashIntact()) {
                return false;
            }
            expectedPreviousHash = record.hash();
        }
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public JournalSearchPage search(JournalSearchCriteria criteria) {
        List<JournalRecord> items = repository.search(criteria);
        long total = repository.countSearch(criteria);
        return new JournalSearchPage(items, total, criteria.page(), criteria.size());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> listEventTypes() {
        return repository.findDistinctEventTypes();
    }

    /** Проверява веригата на всеки агрегат — една заявка за целия журнал
     * ({@link JournalRecordRepository#findAllOrderedByAggregateAndSequence}), групирано в
     * паметта, вместо отделна {@code findChain} заявка per агрегат (виж код ревюто от
     * 2026-09-05: при хиляди партиди "Провери целостта" правеше хиляди round-trip-а).
     * Целият журнал е партиониран по агрегат (previousHash свързва записи само в рамките
     * на един и същ aggregate_id), затова "цялост на журнала" означава "всички вериги са
     * непокътнати". */
    @Override
    @Transactional(readOnly = true)
    public LedgerIntegrityReport verify() {
        Map<RegistryIdentifier, List<JournalRecord>> byAggregate = new LinkedHashMap<>();
        for (JournalRecord record : repository.findAllOrderedByAggregateAndSequence()) {
            byAggregate.computeIfAbsent(record.aggregateId(), id -> new ArrayList<>()).add(record);
        }
        List<RegistryIdentifier> corrupted = new ArrayList<>();
        for (var entry : byAggregate.entrySet()) {
            if (!isChainIntact(entry.getValue())) {
                corrupted.add(entry.getKey());
            }
        }
        return new LedgerIntegrityReport(byAggregate.size(), corrupted, Instant.now());
    }
}
