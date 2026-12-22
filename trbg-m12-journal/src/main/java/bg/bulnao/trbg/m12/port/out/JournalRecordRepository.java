package bg.bulnao.trbg.m12.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.domain.JournalSearchCriteria;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Изходен порт: съхранение на журнални записи. Реализацията (adapter/out/persistence)
 * трябва да гарантира append-only на ниво база данни (без UPDATE/DELETE права).
 */
public interface JournalRecordRepository {

    void save(JournalRecord record);

    /** Изключително заключване на веригата на агрегата, пазено от базата до commit/rollback —
     * важи и между няколко инстанции на приложението. */
    void lockChain(RegistryIdentifier aggregateId);

    List<JournalRecord> findChain(RegistryIdentifier aggregateId);

    Optional<JournalRecord> findLatest(RegistryIdentifier aggregateId);

    /** Междуагрегатна справка за отчетност (М13) — не за оперативни модули. */
    List<JournalRecord> findByEventTypesAndOccurredAtBetween(List<String> eventTypes, Instant from, Instant to);

    /** Междуагрегатно търсене по филтри с пагинация — за административния екран (виж {@code SearchJournal}). */
    List<JournalRecord> search(JournalSearchCriteria criteria);

    long countSearch(JournalSearchCriteria criteria);

    List<String> findDistinctEventTypes();

    /** Всички агрегати, за които има поне един журнален запис — за пълна проверка на целостта. */
    List<RegistryIdentifier> findDistinctAggregateIds();

    /** Целият журнал, подреден по (aggregate_id, sequence_no) — за {@code verify()} да групира
     * веднъж в паметта вместо отделна {@link #findChain} заявка per агрегат. */
    List<JournalRecord> findAllOrderedByAggregateAndSequence();
}
