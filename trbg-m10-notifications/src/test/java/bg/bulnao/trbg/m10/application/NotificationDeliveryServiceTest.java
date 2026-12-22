package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.event.NotificationDelivered;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationDeliveryServiceTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final EmailSenderPort email = mock(EmailSenderPort.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final NotificationDeliveryService service = new NotificationDeliveryService(
            repository, email, journal, transactions, "https://registar.example.bg");

    private Notification stored(NotificationStatus status) {
        Notification n = new Notification(RegistryIdentifier.generate(), Optional.empty(), NotificationChannel.EMAIL,
                Optional.of("ri@example.bg"), Optional.empty(), "Тема", "Текст", Instant.now(), status, Optional.empty());
        when(repository.findById(n.id())).thenReturn(Optional.of(n));
        return n;
    }

    @Test
    void pending_email_is_sent_with_prefix_and_footer_and_marked_sent() {
        Notification n = stored(NotificationStatus.PENDING);

        service.deliver(new NotificationDeliveryRequested(n.id()));

        verify(email).send(eq("ri@example.bg"), eq("Регистър за прозрачност: Тема"),
                argThat(body -> body.startsWith("Текст\n\n--\n") && body.endsWith("https://registar.example.bg")));
        verify(repository).save(n.withDeliveryResult(NotificationStatus.SENT, Optional.empty()));
        verify(journal).append(argThat(e -> e instanceof NotificationDelivered d
                && d.aggregateId().equals(n.id()) && d.status().equals("SENT")), any());
    }

    /** Докато пощенският сървър се бави, не се държи транзакция (връзка към базата). */
    @Test
    void sends_outside_a_transaction_and_records_the_result_inside_one() throws Exception {
        Notification n = stored(NotificationStatus.PENDING);

        service.onDeliveryRequested(new NotificationDeliveryRequested(n.id()));

        var order = inOrder(email, transactions, repository, journal);
        order.verify(email).send(any(), any(), any());
        order.verify(transactions).getTransaction(any());
        order.verify(repository).save(any());
        order.verify(journal).append(any(), any());
        order.verify(transactions).commit(any());
        assertThat(NotificationDeliveryService.class.getMethod("onDeliveryRequested", NotificationDeliveryRequested.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isFalse();
    }

    @Test
    void smtp_failure_is_recorded_failed_with_reason() {
        Notification n = stored(NotificationStatus.PENDING);
        doThrow(new RuntimeException("Connection refused")).when(email).send(any(), any(), any());

        service.deliver(new NotificationDeliveryRequested(n.id()));

        verify(repository).save(n.withDeliveryResult(NotificationStatus.FAILED, Optional.of("Connection refused")));
    }

    @Test
    void already_delivered_notification_is_not_sent_again() {
        Notification n = stored(NotificationStatus.SENT);

        service.deliver(new NotificationDeliveryRequested(n.id()));

        verifyNoInteractions(email, journal);
        verify(repository, never()).save(any());
        assertThat(n.status()).isEqualTo(NotificationStatus.SENT);
    }
}
