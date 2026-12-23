package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LegalRepresentativesRefresherTest {

    private final RegistryIdentifier id = RegistryIdentifier.generate();

    /** Е-пощата е сменена, докато справките в RegiX текат — не бива да се върне старата. */
    @Test
    void a_change_made_during_the_lookups_is_kept() {
        ReconciliationPlanner planner = mock(ReconciliationPlanner.class);
        FindRegistryRecord find = mock(FindRegistryRecord.class);
        ChangeParticulars change = mock(ChangeParticulars.class);
        ReconciliationItem item = mock(ReconciliationItem.class);
        when(item.deregistrationReason()).thenReturn(Optional.empty());
        when(item.proposedRegixRepresentatives()).thenReturn(Optional.of(List.of(
                new Person("EGN", "2222222222", "Нова", Optional.empty(), "Управителка", Optional.of("REGIX")))));
        when(find.findById(id)).thenReturn(Optional.of(record("old@example.bg")), Optional.of(record("new@example.bg")));
        when(planner.plan(any(), any(), any())).thenReturn(Optional.of(item));

        new LegalRepresentativesRefresher(planner, find, change).refresh(id, Actor.AutomatedSystem.TRBG);

        verify(change).changeParticulars(eq(id), argThat(p -> p.email().equals("new@example.bg")), any(), any(), any(),
                any(), any());
    }

    private RegistryRecord record(String email) {
        return RegistryRecord.restore(id, EntryType.LEGAL_ENTITY, new LegalEntityParticulars(
                        new EntityIdentity("BG", "Агенция по вписванията", "123456789", "АКМЕ ЕООД"),
                        List.of(new Person("EGN", "1111111111", "Стар", Optional.empty(), "Управител", Optional.of("REGIX"))),
                        email, "+359888000000", 1), null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.REGISTERED, null, null, UUID.randomUUID(), null);
    }
}
