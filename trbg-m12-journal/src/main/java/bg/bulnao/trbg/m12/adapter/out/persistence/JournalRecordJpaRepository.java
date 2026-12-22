package bg.bulnao.trbg.m12.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code search}/{@code countSearch} за М12 минават през
 * {@link JpaSpecificationExecutor} ({@code JournalRecordSpecifications}), не JPQL
 * {@code @Query} с {@code (:param IS NULL OR ...)} клонове — тази JPQL форма
 * многократно се оказа нестабилна с Hibernate 6 + PostgreSQL, когато същият
 * именуван параметър се ползва едновременно в IS NULL проверка и в реално
 * сравнение: Hibernate не можеше еднозначно да определи JDBC типа му,
 * PostgreSQL driver-ът гърмеше с {@code function lower(bytea) does not exist}
 * (за String филтъра) и {@code could not determine data type of parameter}
 * (за Instant филтрите) — и двете хванати на живия деплоймънт. Спецификациите
 * просто не добавят предикат за отсъстващ филтър, вместо да го маскират зад
 * IS NULL клон в SQL-а.
 */
interface JournalRecordJpaRepository extends JpaRepository<JournalRecordEntity, UUID>,
        JpaSpecificationExecutor<JournalRecordEntity> {

    /** Postgres advisory lock за транзакцията. Обвит в count(*), защото функцията връща void.
     * Колизия на хеша само сериализира излишно два агрегата. */
    @Query(value = "SELECT count(*) FROM (SELECT pg_advisory_xact_lock(hashtextextended(:aggregateId, 0))) AS l",
            nativeQuery = true)
    long lockChain(@Param("aggregateId") String aggregateId);

    List<JournalRecordEntity> findByAggregateIdOrderBySequenceNoAsc(UUID aggregateId);

    /** Целият журнал, подреден по агрегат — за {@code VerifyLedgerIntegrity#verify()}, за да
     * не прави отделна заявка per агрегат (виж код ревюто от 2026-09-05). */
    List<JournalRecordEntity> findAllByOrderByAggregateIdAscSequenceNoAsc();

    Optional<JournalRecordEntity> findFirstByAggregateIdOrderBySequenceNoDesc(UUID aggregateId);

    List<JournalRecordEntity> findByEventTypeInAndOccurredAtBetweenOrderBySequenceNoAsc(
            List<String> eventTypes, Instant from, Instant to);

    @Query("SELECT DISTINCT e.eventType FROM JournalRecordEntity e ORDER BY e.eventType")
    List<String> findDistinctEventTypes();

    @Query("SELECT DISTINCT e.aggregateId FROM JournalRecordEntity e")
    List<UUID> findDistinctAggregateIds();
}
