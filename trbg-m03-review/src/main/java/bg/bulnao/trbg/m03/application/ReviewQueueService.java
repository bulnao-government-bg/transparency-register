package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.Particulars;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.ReviewSubmission;
import bg.bulnao.trbg.m03.domain.ReviewQueueItem;
import bg.bulnao.trbg.m03.port.in.EnforceCorrectionDeadlines;
import bg.bulnao.trbg.m03.port.in.ListReviewQueue;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Изгражда работния списък на М03 върху проекцията на М01 (кои партиди в кой
 * статус) и журнала на М12 (откога партидата е в текущия статус — за 7-дневния
 * срок по чл. 7, ал. 1–3 от Наредбата). Не държи собствено състояние.
 */
@Service
public class ReviewQueueService implements ListReviewQueue, EnforceCorrectionDeadlines {

    private static final Logger log = LoggerFactory.getLogger(ReviewQueueService.class);
    private static final String EVENT_TYPE_UNDER_REVIEW = "RegistrationUnderReview";
    private static final String EVENT_TYPE_CORRECTIONS_REQUESTED = "CorrectionsRequested";
    private static final String REMINDER_TEMPLATE = "CORRECTIONS_DEADLINE_REMINDER";
    /** Прозорец (1, 2] дни преди края на срока — виж {@link #remindApproachingDeadlines}. */
    private static final Duration REMINDER_FROM = Duration.ofDays(1);
    private static final Duration REMINDER_UNTIL = Duration.ofDays(2);
    private static final DateTimeFormatter DEADLINE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy 'г.,' HH:mm 'ч.'").withZone(ZoneId.of("Europe/Sofia"));
    private static final String SERVICE_DELETION_REASON =
            "Неизпълнени указания за отстраняване на нередовности в 7-дневния срок по чл. 7, ал. 3 от Наредбата.";

    private final FindRegistryRecord findRegistryRecord;
    private final ReviewSubmission reviewSubmission;
    private final ReadJournal readJournal;
    private final SendNotification sendNotification;
    private final AppendJournalEntry journal;
    private final TransactionTemplate tx;

    public ReviewQueueService(FindRegistryRecord findRegistryRecord,
                               ReviewSubmission reviewSubmission,
                               ReadJournal readJournal,
                               SendNotification sendNotification,
                               AppendJournalEntry journal,
                               PlatformTransactionManager transactionManager) {
        this.findRegistryRecord = findRegistryRecord;
        this.reviewSubmission = reviewSubmission;
        this.readJournal = readJournal;
        this.sendNotification = sendNotification;
        this.journal = journal;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewQueueItem> listAwaitingReview() {
        return toQueueItems(RegistrationStatus.UNDER_REVIEW, EVENT_TYPE_UNDER_REVIEW);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewQueueItem> listAwaitingCorrections() {
        return toQueueItems(RegistrationStatus.CORRECTIONS_REQUESTED, EVENT_TYPE_CORRECTIONS_REQUESTED);
    }

    /** Всяка партида е в собствена транзакция — грешка при една не връща назад и не спира останалите. */
    @Override
    public int enforce(Actor actor) {
        Instant now = Instant.now();
        int deleted = 0;
        for (ReviewQueueItem item : toQueueItems(RegistrationStatus.CORRECTIONS_REQUESTED, EVENT_TYPE_CORRECTIONS_REQUESTED)) {
            if (!item.isOverdue(now)) {
                continue;
            }
            try {
                if (Boolean.TRUE.equals(tx.execute(status -> delete(item.registryRecordId(), actor)))) {
                    deleted++;
                }
            } catch (RuntimeException e) {
                log.error("Служебното изтриване по чл. 7, ал. 3 за партида {} пропадна.", item.registryRecordId(), e);
            }
        }
        return deleted;
    }

    /** Заключване, после прочитане: подадена междувременно корекция (М02 заключва същата партида) не се изтрива. */
    private boolean delete(RegistryIdentifier id, Actor actor) {
        journal.lockChain(id);
        boolean stillWaiting = findRegistryRecord.findById(id)
                .map(record -> record.status() == RegistrationStatus.CORRECTIONS_REQUESTED)
                .orElse(false);
        if (stillWaiting) {
            reviewSubmission.deleteSubmissionData(id, SERVICE_DELETION_REASON, actor);
        }
        return stillWaiting;
    }

    @Override
    public int remindApproachingDeadlines(Actor actor) {
        return remindApproachingDeadlines(actor, Instant.now());
    }

    int remindApproachingDeadlines(Actor actor, Instant now) {
        int reminded = 0;
        for (ReviewQueueItem item : toQueueItems(RegistrationStatus.CORRECTIONS_REQUESTED, EVENT_TYPE_CORRECTIONS_REQUESTED)) {
            Duration remaining = Duration.between(now, item.deadline());
            if (remaining.compareTo(REMINDER_FROM) > 0 && remaining.compareTo(REMINDER_UNTIL) <= 0) {
                try {
                    remind(item, actor);
                    reminded++;
                } catch (RuntimeException e) {
                    log.error("Напомнянето за партида {} пропадна.", item.registryRecordId(), e);
                }
            }
        }
        return reminded;
    }

    private void remind(ReviewQueueItem item, Actor actor) {
        Map<String, String> params = Map.of("name", Objects.toString(item.name(), ""),
                "deadline", DEADLINE_FORMAT.format(item.deadline()));
        Optional<NotificationTarget> target = Optional.of(new NotificationTarget.ForRegistryRecord(item.registryRecordId()));
        sendNotification.sendUsingTemplate(target, NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                REMINDER_TEMPLATE, params, actor);
        findRegistryRecord.findById(item.registryRecordId())
                .map(record -> record.particulars().email())
                .filter(email -> email != null && !email.isBlank())
                .ifPresent(email -> sendNotification.sendUsingTemplate(target, NotificationChannel.EMAIL,
                        Optional.of(email), REMINDER_TEMPLATE, params, actor));
    }

    private List<ReviewQueueItem> toQueueItems(RegistrationStatus status, String statusEnteredEventType) {
        List<RegistryRecord> records = findRegistryRecord.findByStatus(status);
        return records.stream()
                .map(record -> ReviewQueueItem.of(
                        record.id(), record.entryType(), displayName(record.particulars()), status,
                        statusSince(record.id(), statusEnteredEventType)))
                .sorted(Comparator.comparing(ReviewQueueItem::statusSince))
                .toList();
    }

    /** Име за разпознаване на реда в работния списък — на ФЛ представителя, на ЮЛ — организацията. */
    private static String displayName(Particulars p) {
        return switch (p) {
            case NaturalPersonParticulars np -> np.person().fullName();
            case LegalEntityParticulars lp -> lp.identity().companyName();
        };
    }

    /**
     * Момента, в който партидата е влязла в текущия статус — последният запис от
     * дадения тип в журналната ѝ верига. При липса (не би трябвало да се случи,
     * ако проекцията и журналът са консистентни) — моментът на последния запис изобщо.
     */
    private Instant statusSince(RegistryIdentifier id, String eventType) {
        List<JournalRecord> chain = readJournal.readChain(id);
        return chain.stream()
                .filter(entry -> entry.eventType().equals(eventType))
                .map(JournalRecord::occurredAt)
                .max(Comparator.naturalOrder())
                .orElseGet(() -> chain.stream()
                        .map(JournalRecord::occurredAt)
                        .max(Comparator.naturalOrder())
                        .orElse(Instant.now()));
    }
}
