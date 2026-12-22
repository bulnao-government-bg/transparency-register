package bg.bulnao.trbg.m03.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.Person;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReconciliationItemTest {

    private static ReconciliationItem item(Optional<String> reason, Optional<List<Person>> proposal) {
        return new ReconciliationItem(UUID.randomUUID(), UUID.randomUUID(), RegistryIdentifier.generate(), "Име",
                Instant.now(), reason, proposal, List.of(), List.of(),
                ReconciliationItem.Decision.PENDING, null);
    }

    @Test
    void actionable_only_with_deregistration_or_proposal() {
        assertFalse(item(Optional.empty(), Optional.empty()).actionable());
        assertTrue(item(Optional.of("починал"), Optional.empty()).actionable());
        assertTrue(item(Optional.empty(), Optional.of(List.of())).actionable());
    }
}
