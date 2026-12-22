package bg.bulnao.trbg.m03.adapter.out.persistence;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.RepresentativeChange;
import bg.bulnao.trbg.m03.domain.ReconciliationRun;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReconciliationRunRepositoryAdapterTest {

    private static final Instant T = Instant.parse("2026-11-20T10:00:00Z");

    @Test
    void run_round_trips() {
        var run = new ReconciliationRun(UUID.randomUUID(), ReconciliationRun.Kind.MANUAL,
                ReconciliationRun.Status.APPLIED, "u", T, T, 5, 5, "a", T);
        assertEquals(run, ReconciliationRunRepositoryAdapter.toDomain(ReconciliationRunRepositoryAdapter.toEntity(run)));
    }

    @Test
    void item_round_trips_with_empty_proposal() {
        var item = new ReconciliationItem(UUID.randomUUID(), UUID.randomUUID(), RegistryIdentifier.generate(), "Име",
                T, Optional.of("починал"), Optional.empty(), List.of(), List.of("бележка"),
                ReconciliationItem.Decision.PENDING, null);
        assertEquals(item, ReconciliationRunRepositoryAdapter.toDomain(ReconciliationRunRepositoryAdapter.toEntity(item)));
    }

    @Test
    void item_round_trips_with_persons_and_changes() {
        var persons = List.of(
                new Person("EGN", "1", "Иван", Optional.of("Петров"), "Иванов", Optional.of("REGIX")),
                new Person("DOB", "1980-01-01", "Джон", Optional.empty(), "Смит", Optional.of("REGIX")));
        var changes = List.of(
                new RepresentativeChange(RepresentativeChange.Kind.ADDED, "EGN", "1", "Иван Петров Иванов", null),
                new RepresentativeChange(RepresentativeChange.Kind.RENAMED, "EGN", "2", "Нов", "Стар"));
        var item = new ReconciliationItem(UUID.randomUUID(), UUID.randomUUID(), RegistryIdentifier.generate(), "Име",
                T, Optional.empty(), Optional.of(persons), changes, List.of(),
                ReconciliationItem.Decision.POSTPONED, "по-късно");
        assertEquals(item, ReconciliationRunRepositoryAdapter.toDomain(ReconciliationRunRepositoryAdapter.toEntity(item)));
    }
}
