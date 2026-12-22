package bg.bulnao.trbg.m10.adapter.out.persistence;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationRepositoryAdapterTest {

    private final NotificationJpaRepository jpa = mock(NotificationJpaRepository.class);
    private final NotificationReadJpaRepository readJpa = mock(NotificationReadJpaRepository.class);
    private final NotificationRepositoryAdapter adapter = new NotificationRepositoryAdapter(jpa, readJpa);

    @Test
    void count_unread_for_inbox_sums_the_three_disjoint_sources() {
        UUID accountId = UUID.randomUUID();
        when(jpa.countUnreadWithoutTarget(accountId)).thenReturn(1L);
        when(jpa.countUnreadByRecipientRole(accountId, "AUDIT_OFFICE_OFFICIAL")).thenReturn(2L);
        when(jpa.countUnreadByRegistryRecordIds(eq(accountId), any())).thenReturn(3L);

        long count = adapter.countUnreadForInbox(accountId, Actor.Role.AUDIT_OFFICE_OFFICIAL,
                List.of(RegistryIdentifier.generate(), RegistryIdentifier.generate()));

        assertThat(count).isEqualTo(6L);
    }

    @Test
    void count_unread_for_inbox_skips_the_records_query_when_no_records() {
        UUID accountId = UUID.randomUUID();
        when(jpa.countUnreadWithoutTarget(accountId)).thenReturn(1L);
        when(jpa.countUnreadByRecipientRole(accountId, "INTEREST_REPRESENTATIVE")).thenReturn(0L);

        long count = adapter.countUnreadForInbox(accountId, Actor.Role.INTEREST_REPRESENTATIVE, List.of());

        assertThat(count).isEqualTo(1L);
        verify(jpa, never()).countUnreadByRegistryRecordIds(any(), any());
    }
}
