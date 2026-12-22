package bg.bulnao.trbg.m12.adapter.out.persistence;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Динамично сглобени филтри за търсенето в журнала (М12) — виж javadoc-а на {@code JournalRecordJpaRepository}. */
class JournalRecordSpecifications {

    private JournalRecordSpecifications() {
    }

    static Specification<JournalRecordEntity> search(UUID aggregateId, String eventType, String actorIdentifier,
                                                       Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (aggregateId != null) {
                predicates.add(cb.equal(root.get("aggregateId"), aggregateId));
            }
            if (eventType != null) {
                predicates.add(cb.equal(root.get("eventType"), eventType));
            }
            if (actorIdentifier != null) {
                predicates.add(cb.like(cb.lower(root.get("actorIdentifier")), "%" + actorIdentifier.toLowerCase() + "%"));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
