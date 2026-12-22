package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.domain.NotificationTemplate;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import bg.bulnao.trbg.m10.port.out.NotificationTemplateRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationTemplateRepository templateRepository = mock(NotificationTemplateRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final NotificationService service = new NotificationService(repository, templateRepository, events, journal);

    @Test
    void internal_inbox_notification_is_sent_immediately_without_async_delivery() {
        Notification result = service.sendRaw(
                Optional.of(new NotificationTarget.ForRegistryRecord(RegistryIdentifier.generate())),
                NotificationChannel.INTERNAL_INBOX,
                Optional.empty(), "Указания за отстраняване на нередовности", "Моля, отстранете...", ACTOR);

        assertThat(result.status()).isEqualTo(NotificationStatus.SENT);
        verify(repository).save(result);
        verify(journal).append(any(), any());
        verifyNoInteractions(events);
    }

    @Test
    void email_is_recorded_pending_and_delivery_is_requested_after_commit() {
        Notification result = service.sendRaw(Optional.empty(), NotificationChannel.EMAIL,
                Optional.of("ri@example.bg"), "Тема", "Текст", ACTOR);

        assertThat(result.status()).isEqualTo(NotificationStatus.PENDING);
        verify(repository).save(result);
        verify(journal).append(any(), any());
        verify(events).publishEvent(new NotificationDeliveryRequested(result.id()));
    }

    @Test
    void email_without_address_fails_immediately_without_delivery() {
        Notification result = service.sendRaw(Optional.empty(), NotificationChannel.EMAIL,
                Optional.of(" "), "Тема", "Текст", ACTOR);

        assertThat(result.status()).isEqualTo(NotificationStatus.FAILED);
        verifyNoInteractions(events);
    }

    @Test
    void template_placeholders_are_substituted_newlines_kept_in_body_only() {
        when(templateRepository.findByCode("CORRECTIONS_REQUESTED")).thenReturn(Optional.of(
                new NotificationTemplate("CORRECTIONS_REQUESTED", 1, "Указания: {{instructions}}",
                        "Указания:\n{{instructions}}", Optional.empty(), List.of("instructions"))));

        Notification result = service.sendUsingTemplate(Optional.empty(), NotificationChannel.INTERNAL_INBOX,
                Optional.empty(), "CORRECTIONS_REQUESTED", Map.of("instructions", "ред 1\r\nред 2"), ACTOR);

        assertThat(result.subject()).isEqualTo("Указания: ред 1  ред 2");
        assertThat(result.body()).isEqualTo("Указания:\nред 1\r\nред 2");
        assertThat(result.templateCode()).contains("CORRECTIONS_REQUESTED");
    }

    @Test
    void missing_template_is_recorded_failed_without_throwing_or_delivering() {
        when(templateRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        Notification result = service.sendUsingTemplate(Optional.empty(), NotificationChannel.EMAIL,
                Optional.of("ri@example.bg"), "NOPE", Map.of(), ACTOR);

        assertThat(result.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(result.failureReason()).hasValueSatisfying(r -> assertThat(r).contains("NOPE"));
        verify(repository).save(result);
        verifyNoInteractions(events);
    }

    @Test
    void count_unread_for_inbox_delegates_to_repository() {
        UUID accountId = UUID.randomUUID();
        var recordIds = List.of(RegistryIdentifier.generate());
        when(repository.countUnreadForInbox(accountId, Actor.Role.INTEREST_REPRESENTATIVE, recordIds)).thenReturn(4L);

        assertThat(service.countUnreadForInbox(accountId, Actor.Role.INTEREST_REPRESENTATIVE, recordIds)).isEqualTo(4L);
    }

    @Test
    void find_emails_caps_page_size() {
        service.findEmails(Optional.empty(), -1, 10_000);

        verify(repository).findEmails(Optional.empty(), 0, 100);
    }

    @Test
    void role_targeted_notification_journals_under_its_own_id_not_a_registry_record() {
        Notification result = service.sendRaw(Optional.of(new NotificationTarget.ForRole(Actor.Role.AUDIT_OFFICE_OFFICIAL)),
                NotificationChannel.INTERNAL_INBOX, Optional.empty(), "Нова партида", "Очаква преглед.", ACTOR);

        assertThat(result.registryRecordId()).isEmpty();
        verify(journal).append(argThat(event -> event.aggregateId().equals(result.id())), any());
    }
}
