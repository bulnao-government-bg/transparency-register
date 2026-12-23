package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationPage;
import bg.bulnao.trbg.m10.domain.NotificationStatus;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.domain.NotificationTemplate;
import bg.bulnao.trbg.m10.domain.event.NotificationSent;
import bg.bulnao.trbg.m10.port.in.FindNotifications;
import bg.bulnao.trbg.m10.port.in.MarkNotificationRead;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m10.port.out.NotificationRepository;
import bg.bulnao.trbg.m10.port.out.NotificationTemplateRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Записва и журнализира съобщения. INTERNAL_INBOX се доставя веднага (самият запис Е
 * доставката). EMAIL/SMS се записват като {@link NotificationStatus#PENDING} в транзакцията
 * на операцията и се доставят асинхронно след commit ({@link NotificationDeliveryService}).
 * Нищо тук не хвърля при неуспешна доставка или липсващ шаблон — резултатът е в
 * {@link NotificationStatus#FAILED}, за да не блокира операцията, предизвикала
 * уведомлението (същият принцип на деградирал режим като в М09).
 */
@Service
public class NotificationService implements SendNotification, FindNotifications, MarkNotificationRead {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository repository;
    private final NotificationTemplateRepository templateRepository;
    private final ApplicationEventPublisher events;
    private final AppendJournalEntry journal;

    public NotificationService(NotificationRepository repository, NotificationTemplateRepository templateRepository,
                                ApplicationEventPublisher events, AppendJournalEntry journal) {
        this.repository = repository;
        this.templateRepository = templateRepository;
        this.events = events;
        this.journal = journal;
    }

    /** Липсващ шаблон (грешна/непусната миграция) не хвърля — записва се FAILED с причината
     * и ERROR в лога; без резервен текст в кода (би се разминавал с шаблона). */
    @Override
    @Transactional
    public Notification sendUsingTemplate(Optional<NotificationTarget> target, NotificationChannel channel,
                                           Optional<String> recipientAddress, String templateCode,
                                           Map<String, String> params, Actor actor) {
        Optional<NotificationTemplate> template = templateRepository.findByCode(templateCode);
        if (template.isEmpty()) {
            log.error("Няма шаблон за съобщение с код {} — уведомлението е записано като FAILED", templateCode);
            return record(target, channel, recipientAddress, Optional.of(templateCode),
                    "[липсващ шаблон " + templateCode + "]", "", NotificationStatus.FAILED,
                    Optional.of("Няма шаблон за съобщение с код " + templateCode), actor);
        }
        String subject = render(template.get().subjectTemplate(), params, true);
        String body = render(template.get().bodyTemplate(), params, false);
        return send(target, channel, recipientAddress, Optional.of(templateCode), subject, body, actor);
    }

    @Override
    @Transactional
    public Notification sendRaw(Optional<NotificationTarget> target, NotificationChannel channel,
                                 Optional<String> recipientAddress, String subject, String body, Actor actor) {
        return send(target, channel, recipientAddress, Optional.empty(), subject, body, actor);
    }

    private Notification send(Optional<NotificationTarget> target, NotificationChannel channel,
                               Optional<String> recipientAddress, Optional<String> templateCode,
                               String subject, String body, Actor actor) {
        if (channel == NotificationChannel.INTERNAL_INBOX) {
            return record(target, channel, recipientAddress, templateCode, subject, body,
                    NotificationStatus.SENT, Optional.empty(), actor);
        }
        if (recipientAddress.filter(a -> !a.isBlank()).isEmpty()) {
            return record(target, channel, recipientAddress, templateCode, subject, body,
                    NotificationStatus.FAILED, Optional.of("Липсва адрес за доставка"), actor);
        }
        Notification pending = record(target, channel, recipientAddress, templateCode, subject, body,
                NotificationStatus.PENDING, Optional.empty(), actor);
        events.publishEvent(new NotificationDeliveryRequested(pending.id()));
        return pending;
    }

    private Notification record(Optional<NotificationTarget> target, NotificationChannel channel,
                                Optional<String> recipientAddress, Optional<String> templateCode,
                                String subject, String body, NotificationStatus status,
                                Optional<String> failureReason, Actor actor) {
        RegistryIdentifier notificationId = RegistryIdentifier.generate();
        Notification notification = new Notification(notificationId, target, channel, recipientAddress,
                templateCode, subject, body, Instant.now(), status, failureReason);
        repository.save(notification);

        RegistryIdentifier aggregateId = notification.registryRecordId().orElse(notificationId);
        var event = new NotificationSent(UUID.randomUUID(), aggregateId, Instant.now(), actor, channel.name(), status.name());
        journal.append(event, PayloadJson.serialize(notification));
        return notification;
    }

    /** Не хвърля за null параметрична стойност (третира като празен низ — "никога не блокира"
     * контрактът на класа). В темата маха CR/LF от стойностите — тя отива директно в SMTP
     * хедър, а необработен `
` е header-injection вектор (код ревюто от 2026-09-05).
     * В текста новите редове се запазват (напр. многоредови указания). */
    static String render(String template, Map<String, String> params, boolean singleLine) {
        String result = template;
        for (var entry : params.entrySet()) {
            String value = entry.getValue() == null ? "" : entry.getValue();
            if (singleLine) {
                value = value.replaceAll("[\r\n]", " ");
            }
            result = result.replace("{{" + entry.getKey() + "}}", value);
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPage findEmails(Optional<NotificationStatus> status, int page, int size) {
        return repository.findEmails(status, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Notification> findById(RegistryIdentifier id) {
        return repository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> findByRegistryRecordId(RegistryIdentifier registryRecordId) {
        return repository.findByRegistryRecordId(registryRecordId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> findByRole(Actor.Role role) {
        return repository.findByRole(role);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> findInboxByRegistryRecordIds(List<RegistryIdentifier> registryRecordIds) {
        return repository.findInboxByRegistryRecordIds(registryRecordIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> findWithoutTarget() {
        return repository.findWithoutTarget();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<RegistryIdentifier> findReadNotificationIds(UUID accountId, List<RegistryIdentifier> notificationIds) {
        return repository.findReadNotificationIds(accountId, notificationIds);
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnreadForInbox(UUID accountId, Actor.Role role, List<RegistryIdentifier> accessibleRecordIds) {
        return repository.countUnreadForInbox(accountId, role, accessibleRecordIds);
    }

    /** Собствеността се проверява от {@code NotificationController}, не тук — виж javadoc-а
     * му (кръгова bean зависимост, hotfix от 2026-09-08). */
    @Override
    @Transactional
    public void markRead(RegistryIdentifier notificationId, UUID accountId) {
        repository.markRead(notificationId, accountId);
    }
}
