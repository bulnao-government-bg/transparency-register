package bg.bulnao.trbg.m12.adapter.out.persistence;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.domain.JournalSearchCriteria;
import bg.bulnao.trbg.m12.port.out.JournalRecordRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Реализация на {@link JournalRecordRepository} върху PostgreSQL/JPA.
 * Пакетно-частна спрямо {@link JournalRecordJpaRepository} — извън адаптера
 * не се използва Spring Data репозиторий директно, само портът.
 */
@Component
class JournalRecordRepositoryAdapter implements JournalRecordRepository {

    private static final String TYPE_PERSON = "PERSON";
    private static final String TYPE_SYSTEM = "SYSTEM";
    /**
     * Стойност в {@code actor_role} за {@link Actor.InstitutionSystem} — ИС на орган по чл. 5
     * през партньорския API. Разграничава го от вътрешния {@link Actor.AutomatedSystem}
     * (напр. {@code trbg-system}), който няма роля. {@code actor_type} остава {@code SYSTEM}
     * (CHECK constraint-ът в V1 допуска само PERSON/SYSTEM) — без нужда от миграция.
     */
    private static final String ROLE_INSTITUTION_SYSTEM = "INSTITUTION_SYSTEM";

    private final JournalRecordJpaRepository jpaRepository;

    JournalRecordRepositoryAdapter(JournalRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(JournalRecord record) {
        jpaRepository.save(toEntity(record));
    }

    @Override
    public void lockChain(RegistryIdentifier aggregateId) {
        jpaRepository.lockChain(aggregateId.asUuid().toString());
    }

    @Override
    public List<JournalRecord> findChain(RegistryIdentifier aggregateId) {
        return jpaRepository.findByAggregateIdOrderBySequenceNoAsc(aggregateId.asUuid())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<JournalRecord> findLatest(RegistryIdentifier aggregateId) {
        return jpaRepository.findFirstByAggregateIdOrderBySequenceNoDesc(aggregateId.asUuid())
                .map(this::toDomain);
    }

    @Override
    public List<JournalRecord> findByEventTypesAndOccurredAtBetween(List<String> eventTypes, Instant from, Instant to) {
        return jpaRepository.findByEventTypeInAndOccurredAtBetweenOrderBySequenceNoAsc(eventTypes, from, to)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<JournalRecord> search(JournalSearchCriteria criteria) {
        Pageable pageable = PageRequest.of(criteria.page(), criteria.size(), Sort.by(Sort.Direction.DESC, "occurredAt"));
        return jpaRepository.findAll(toSpecification(criteria), pageable)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public long countSearch(JournalSearchCriteria criteria) {
        return jpaRepository.count(toSpecification(criteria));
    }

    private static Specification<JournalRecordEntity> toSpecification(JournalSearchCriteria criteria) {
        UUID aggregateId = criteria.aggregateId() != null ? criteria.aggregateId().asUuid() : null;
        return JournalRecordSpecifications.search(aggregateId, criteria.eventType(), criteria.actorIdentifier(),
                criteria.from(), criteria.to());
    }

    @Override
    public List<String> findDistinctEventTypes() {
        return jpaRepository.findDistinctEventTypes();
    }

    @Override
    public List<RegistryIdentifier> findDistinctAggregateIds() {
        return jpaRepository.findDistinctAggregateIds().stream().map(RegistryIdentifier::of).toList();
    }

    @Override
    public List<JournalRecord> findAllOrderedByAggregateAndSequence() {
        return jpaRepository.findAllByOrderByAggregateIdAscSequenceNoAsc().stream().map(this::toDomain).toList();
    }

    private JournalRecordEntity toEntity(JournalRecord r) {
        String actorType;
        String actorIdentifier;
        String actorRole = null;
        switch (r.actor()) {
            case Actor.Person person -> {
                actorType = TYPE_PERSON;
                actorIdentifier = person.identifier();
                actorRole = person.role().name();
            }
            case Actor.AutomatedSystem system -> {
                actorType = TYPE_SYSTEM;
                actorIdentifier = system.name();
            }
            case Actor.InstitutionSystem institution -> {
                actorType = TYPE_SYSTEM;
                actorIdentifier = institution.authorityBodyCode();
                actorRole = ROLE_INSTITUTION_SYSTEM;
                // operatorReference не се записва тук — партньорската операторска референция
                // е per-request и се пази в дневника на партньорските заявки (V38), не в журнала.
            }
        }
        return new JournalRecordEntity(
                r.id(), r.aggregateId().asUuid(), r.eventType(), r.payloadJson(),
                actorType, actorIdentifier, actorRole,
                r.occurredAt(), r.qualifiedTimestamp().timestamp(), r.qualifiedTimestamp().issuer(),
                r.qualifiedTimestamp().tokenRfc3161(), r.previousHash(), r.hash());
    }

    private JournalRecord toDomain(JournalRecordEntity e) {
        Actor actor;
        if (TYPE_PERSON.equals(e.getActorType())) {
            actor = new Actor.Person(e.getActorIdentifier(), Actor.Role.parse(e.getActorRole()));
        } else if (ROLE_INSTITUTION_SYSTEM.equals(e.getActorRole())) {
            actor = new Actor.InstitutionSystem(e.getActorIdentifier());
        } else {
            actor = new Actor.AutomatedSystem(e.getActorIdentifier());
        }
        QualifiedTimestamp timestamp = new QualifiedTimestamp(
                e.getTimestampAt(), e.getTimestampIssuer(), e.getTimestampToken());
        return JournalRecord.restore(
                e.getId(), RegistryIdentifier.of(e.getAggregateId()), e.getEventType(), e.getPayloadJson(),
                actor, e.getOccurredAt(), timestamp, e.getPreviousHash(), e.getHash(),
                JournalRecord.actorSeal(e.getActorType(), e.getActorRole(), e.getActorIdentifier()));
    }
}
