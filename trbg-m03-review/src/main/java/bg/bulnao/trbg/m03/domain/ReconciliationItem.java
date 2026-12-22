package bg.bulnao.trbg.m03.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.Person;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Предложение по една партида в пускане на равнението. */
public record ReconciliationItem(UUID id, UUID runId, RegistryIdentifier recordId, String subjectName,
                                 Instant recordModifiedAt, Optional<String> deregistrationReason,
                                 Optional<List<Person>> proposedRegixRepresentatives,
                                 List<RepresentativeChange> changes, List<String> notes,
                                 Decision decision, String decisionNote) {

    public enum Decision { PENDING, APPLIED, POSTPONED, SKIPPED_STALE, FAILED }

    public record RepresentativeChange(Kind kind, String identifierType, String identifier,
                                       String fullName, String previousFullName) {
        public enum Kind { ADDED, REMOVED, RENAMED, BIRTH_DATE_CHANGED }
    }

    public boolean actionable() {
        return deregistrationReason.isPresent() || proposedRegixRepresentatives.isPresent();
    }
}
