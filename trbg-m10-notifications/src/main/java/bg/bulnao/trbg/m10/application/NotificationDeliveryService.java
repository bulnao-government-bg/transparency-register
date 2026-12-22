package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.event.NotificationDelivered;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Асинхронна доставка на EMAIL уведомления — СЛЕД commit на операцията, която ги е
 * поискала, в отделна нишка. Така бавен/недостъпен SMTP (до 10 сек таймаут на писмо) не
 * задържа заявката, а провалената операция (rollback) не праща писма за нещо, което не се е случило.
 *
 * <p>ponytail: опашката е в паметта (Spring {@code applicationTaskExecutor}) — доставки,
 * неизпълнени при рестарт/деплой, се губят и записът остава PENDING (видим в „Изходящи
 * е-писма"). Outbox таблица + scheduler с повторни опити, ако загубите станат проблем.
 */
@Service
public class NotificationDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryService.class);

    static final String SUBJECT_PREFIX = "Регистър за прозрачност: ";

    private final NotificationRepository repository;
    private final EmailSenderPort emailSenderPort;
    private final AppendJournalEntry journal;
    private final TransactionTemplate recording;
    private final String footer;

    public NotificationDeliveryService(NotificationRepository repository, EmailSenderPort emailSenderPort,
                                       AppendJournalEntry journal, PlatformTransactionManager transactionManager,
                                       @Value("${trbg.public.base-url}") String publicBaseUrl) {
        this.repository = repository;
        this.emailSenderPort = emailSenderPort;
        this.journal = journal;
        this.recording = new TransactionTemplate(transactionManager);
        this.recording.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.footer = "\n\n--\nТова е автоматично съобщение от Регистъра за прозрачност на Сметната палата. "
                + "Моля, не отговаряйте на него.\n" + publicBaseUrl;
    }

    /** fallbackExecution: повикване извън транзакция (напр. тестове) също доставя. */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeliveryRequested(NotificationDeliveryRequested request) {
        deliver(request);
    }

    void deliver(NotificationDeliveryRequested request) {
        Optional<Notification> found = repository.findById(request.notificationId());
        if (found.isEmpty() || found.get().status() != NotificationStatus.PENDING) {
            return; // вече доставено/обработено — не пращаме два пъти
        }
        Notification notification = found.get();

        NotificationStatus status;
        Optional<String> failureReason;
        try {
            send(notification);
            status = NotificationStatus.SENT;
            failureReason = Optional.empty();
        } catch (RuntimeException ex) {
            log.warn("Неуспешна доставка по канал {}: {}", notification.channel(), ex.getMessage());
            status = NotificationStatus.FAILED;
            failureReason = Optional.ofNullable(ex.getMessage());
        }

        Notification delivered = notification.withDeliveryResult(status, failureReason);
        NotificationStatus result = status;
        // транзакция (връзка към базата) само за записа — не и докато се чака пощенският сървър
        recording.executeWithoutResult(tx -> {
            repository.save(delivered);
            journal.append(new NotificationDelivered(UUID.randomUUID(), notification.id(), Instant.now(),
                            Actor.AutomatedSystem.TRBG, notification.channel().name(), result.name()),
                    PayloadJson.serialize(delivered));
        });
    }

    private void send(Notification notification) {
        String address = notification.recipientAddress()
                .orElseThrow(() -> new DomainException("Липсва адрес за доставка"));
        switch (notification.channel()) {
            case EMAIL -> emailSenderPort.send(address, SUBJECT_PREFIX + notification.subject(),
                    notification.body() + footer);
            case INTERNAL_INBOX -> { /* не минава оттук — записът Е доставката */ }
        }
    }
}
