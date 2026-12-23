package bg.bulnao.trbg.m10.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.FindNotifications;
import bg.bulnao.trbg.m10.port.in.MarkNotificationRead;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m10.port.out.RegistryRecordAccessPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NotificationControllerTest {

    private final RegistryIdentifier record = RegistryIdentifier.generate();
    private final FindNotifications findNotifications = mock(FindNotifications.class);
    private final RegistryRecordAccessPort accessPort = mock(RegistryRecordAccessPort.class);
    private final NotificationController controller = new NotificationController(mock(SendNotification.class),
            findNotifications, mock(MarkNotificationRead.class), accessPort);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void the_representative_sees_the_inbox_entry_but_not_the_email_copies() {
        signIn(Actor.Role.INTEREST_REPRESENTATIVE);

        assertThat(controller.inbox(record.asUuid().toString())).singleElement().satisfies(n -> {
            assertThat(n.channel()).isEqualTo("INTERNAL_INBOX");
            assertThat(n.recipientAddress()).isNull();
        });
    }

    @Test
    void staff_still_see_the_emails_and_their_status_but_no_address() {
        signIn(Actor.Role.AUDIT_OFFICE_OFFICIAL);

        assertThat(controller.inbox(record.asUuid().toString()))
                .extracting(NotificationController.NotificationResponse::channel)
                .containsExactly("INTERNAL_INBOX", "EMAIL");
        assertThat(controller.inbox(record.asUuid().toString()))
                .extracting(NotificationController.NotificationResponse::recipientAddress)
                .containsOnlyNulls();
    }

    @Test
    void my_inbox_joins_all_accessible_records_and_untargeted_messages() {
        signIn(Actor.Role.INTEREST_REPRESENTATIVE);
        when(accessPort.accessibleRecordIds(any(), any())).thenReturn(List.of(record));
        when(findNotifications.findInboxByRegistryRecordIds(List.of(record)))
                .thenReturn(List.of(notification(NotificationChannel.INTERNAL_INBOX, null)));
        when(findNotifications.findWithoutTarget())
                .thenReturn(List.of(notification(NotificationChannel.INTERNAL_INBOX, "x@example.bg")));

        assertThat(controller.myInbox()).hasSize(2).allSatisfy(n -> assertThat(n.recipientAddress()).isNull());
    }

    private void signIn(Actor.Role role) {
        TrbgUserDetails user = mock(TrbgUserDetails.class);
        when(user.accountId()).thenReturn(UUID.randomUUID());
        when(user.personIdentifier()).thenReturn("9005171234");
        when(user.actor()).thenReturn(new Actor.Person("9005171234", role));
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(accessPort.isAccessibleBy(any(), any(), any())).thenReturn(true);
        when(findNotifications.findByRegistryRecordId(record)).thenReturn(List.of(
                notification(NotificationChannel.INTERNAL_INBOX, null),
                notification(NotificationChannel.EMAIL, "someone@example.bg")));
        when(findNotifications.findReadNotificationIds(any(), any())).thenReturn(java.util.Set.of());
    }

    private Notification notification(NotificationChannel channel, String address) {
        return new Notification(RegistryIdentifier.generate(), Optional.of(new NotificationTarget.ForRegistryRecord(record)),
                channel, Optional.ofNullable(address), Optional.empty(), "Тема", "Текст", Instant.now(),
                NotificationStatus.SENT, Optional.empty());
    }
}
