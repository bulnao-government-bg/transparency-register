package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.ReviewSubmission;
import bg.bulnao.trbg.m03.domain.ReviewQueueItem;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.springframework.transaction.PlatformTransactionManager;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ReviewQueueServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    @Test
    void record_under_review_within_deadline_is_not_overdue() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        ReviewSubmission reviewSubmission = mock(ReviewSubmission.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord record = registryRecord(RegistrationStatus.UNDER_REVIEW);
        Instant twoDaysAgo = Instant.now().minus(2, ChronoUnit.DAYS);
        when(findRegistryRecord.findByStatus(RegistrationStatus.UNDER_REVIEW)).thenReturn(List.of(record));
        when(readJournal.readChain(record.id())).thenReturn(List.of(
                journalEntry(record.id(), "RegistrationUnderReview", twoDaysAgo)));

        ReviewQueueService service = new ReviewQueueService(findRegistryRecord, reviewSubmission, readJournal, mock(SendNotification.class),
                mock(AppendJournalEntry.class), mock(PlatformTransactionManager.class));

        List<ReviewQueueItem> queue = service.listAwaitingReview();

        assertThat(queue).hasSize(1);
        assertThat(queue.get(0).statusSince()).isEqualTo(twoDaysAgo);
        assertThat(queue.get(0).isOverdue(Instant.now())).isFalse();
    }

    @Test
    void enforce_deletes_submission_data_only_for_overdue_corrections_requested_records() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        ReviewSubmission reviewSubmission = mock(ReviewSubmission.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord overdue = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);
        RegistryRecord withinDeadline = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);

        when(findRegistryRecord.findByStatus(RegistrationStatus.CORRECTIONS_REQUESTED))
                .thenReturn(List.of(overdue, withinDeadline));
        when(readJournal.readChain(overdue.id())).thenReturn(List.of(
                journalEntry(overdue.id(), "CorrectionsRequested", Instant.now().minus(10, ChronoUnit.DAYS))));
        when(readJournal.readChain(withinDeadline.id())).thenReturn(List.of(
                journalEntry(withinDeadline.id(), "CorrectionsRequested", Instant.now().minus(1, ChronoUnit.DAYS))));

        when(findRegistryRecord.findById(overdue.id())).thenReturn(Optional.of(overdue));
        ReviewQueueService service = new ReviewQueueService(findRegistryRecord, reviewSubmission, readJournal, mock(SendNotification.class),
                mock(AppendJournalEntry.class), mock(PlatformTransactionManager.class));

        int deleted = service.enforce(ACTOR);

        assertThat(deleted).isEqualTo(1);
        verify(reviewSubmission).deleteSubmissionData(eq(overdue.id()), any(), eq(ACTOR));
        verify(reviewSubmission, never()).deleteSubmissionData(eq(withinDeadline.id()), any(), any());
    }

    @Test
    void remind_notifies_only_records_with_one_to_two_days_left() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        SendNotification send = mock(SendNotification.class);

        RegistryRecord dueSoon = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);   // изтича утре
        RegistryRecord dueTomorrow = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED); // изтича днес — вече напомнена
        RegistryRecord fresh = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);     // изтича след 5 дни
        when(findRegistryRecord.findByStatus(RegistrationStatus.CORRECTIONS_REQUESTED))
                .thenReturn(List.of(dueSoon, dueTomorrow, fresh));
        when(findRegistryRecord.findById(dueSoon.id())).thenReturn(Optional.of(dueSoon));
        when(readJournal.readChain(dueSoon.id())).thenReturn(List.of(
                journalEntry(dueSoon.id(), "CorrectionsRequested", Instant.parse("2026-11-04T09:00:00Z"))));
        when(readJournal.readChain(dueTomorrow.id())).thenReturn(List.of(
                journalEntry(dueTomorrow.id(), "CorrectionsRequested", Instant.parse("2026-11-03T09:00:00Z"))));
        when(readJournal.readChain(fresh.id())).thenReturn(List.of(
                journalEntry(fresh.id(), "CorrectionsRequested", Instant.parse("2026-11-09T09:00:00Z"))));

        ReviewQueueService service = new ReviewQueueService(findRegistryRecord, mock(ReviewSubmission.class), readJournal, send,
                mock(AppendJournalEntry.class), mock(PlatformTransactionManager.class));

        // 10.11.2026 (вторник) в 03:00 ч. София — нощната задача
        assertThat(service.remindApproachingDeadlines(ACTOR, Instant.parse("2026-11-10T01:00:00Z"))).isEqualTo(1);
        var target = Optional.<NotificationTarget>of(new NotificationTarget.ForRegistryRecord(dueSoon.id()));
        verify(send).sendUsingTemplate(eq(target), eq(NotificationChannel.INTERNAL_INBOX), eq(Optional.empty()),
                eq("CORRECTIONS_DEADLINE_REMINDER"), anyMap(), eq(ACTOR));
        verify(send).sendUsingTemplate(eq(target), eq(NotificationChannel.EMAIL), eq(Optional.of("ivan@example.bg")),
                eq("CORRECTIONS_DEADLINE_REMINDER"), anyMap(), eq(ACTOR));
        verify(send, times(2)).sendUsingTemplate(any(), any(), any(), any(), anyMap(), any());
    }

    @Test
    void corrections_expire_only_after_the_whole_seventh_day() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        ReviewSubmission reviewSubmission = mock(ReviewSubmission.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        RegistryRecord record = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.CORRECTIONS_REQUESTED)).thenReturn(List.of(record));
        var sofia = java.time.ZoneId.of("Europe/Sofia");
        when(readJournal.readChain(record.id())).thenReturn(List.of(journalEntry(record.id(), "CorrectionsRequested",
                java.time.LocalDate.now(sofia).minusDays(7).atStartOfDay(sofia).plusMinutes(1).toInstant())));

        assertThat(new ReviewQueueService(findRegistryRecord, reviewSubmission, readJournal, mock(SendNotification.class),
                mock(AppendJournalEntry.class), mock(PlatformTransactionManager.class))
                .enforce(ACTOR)).isZero();
        verifyNoInteractions(reviewSubmission);
    }

    /** Една проблемна партида не спира останалите; подадена междувременно корекция не се изтрива. */
    @Test
    void one_failing_record_does_not_stop_the_others() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        ReviewSubmission reviewSubmission = mock(ReviewSubmission.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        RegistryRecord broken = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);
        RegistryRecord resubmitted = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);
        RegistryRecord overdue = registryRecord(RegistrationStatus.CORRECTIONS_REQUESTED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.CORRECTIONS_REQUESTED))
                .thenReturn(List.of(broken, resubmitted, overdue));
        for (RegistryRecord r : List.of(broken, resubmitted, overdue)) {
            when(readJournal.readChain(r.id())).thenReturn(List.of(
                    journalEntry(r.id(), "CorrectionsRequested", Instant.now().minus(12, ChronoUnit.DAYS))));
            when(findRegistryRecord.findById(r.id())).thenReturn(Optional.of(r));
        }
        when(findRegistryRecord.findById(resubmitted.id()))
                .thenReturn(Optional.of(registryRecord(RegistrationStatus.UNDER_REVIEW)));
        doThrow(new IllegalStateException("повреден запис")).when(reviewSubmission)
                .deleteSubmissionData(eq(broken.id()), any(), any());

        int deleted = new ReviewQueueService(findRegistryRecord, reviewSubmission, readJournal,
                mock(SendNotification.class), journal, mock(PlatformTransactionManager.class)).enforce(ACTOR);

        assertThat(deleted).isEqualTo(1);
        verify(reviewSubmission).deleteSubmissionData(eq(overdue.id()), any(), eq(ACTOR));
        verify(reviewSubmission, never()).deleteSubmissionData(eq(resubmitted.id()), any(), any());
        verify(journal).lockChain(overdue.id());
    }

    private static RegistryRecord registryRecord(RegistrationStatus status) {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(
                person, "ivan@example.bg", "+359888000000", Optional.empty());
        List<String> policyAreas = List.of("09");
        List<String> areaOfInterest = List.of("1400");
        List<DraftActReference> draftActs =
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, policyAreas, areaOfInterest, draftActs, status, null, null, null, null);
    }

    private static JournalRecord journalEntry(RegistryIdentifier aggregateId, String eventType, Instant occurredAt) {
        return JournalRecord.restore(UUID.randomUUID(), aggregateId, eventType, "{}", ACTOR, occurredAt,
                QualifiedTimestamp.mock(occurredAt), null, "hash");
    }
}
