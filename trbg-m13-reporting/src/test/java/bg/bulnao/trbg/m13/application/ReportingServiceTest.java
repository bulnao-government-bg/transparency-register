package bg.bulnao.trbg.m13.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m03.port.in.ListReviewQueue;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import bg.bulnao.trbg.m13.domain.AttendeeWithoutRegistrationNumber;
import bg.bulnao.trbg.m13.domain.ContactCountReport;
import bg.bulnao.trbg.m13.domain.LateMeetingReport;
import bg.bulnao.trbg.m13.domain.StatisticsReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportingServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    @Test
    void statistics_counts_journal_events_and_breaks_down_meetings_by_authority_body() {
        ListReviewQueue listReviewQueue = mock(ListReviewQueue.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        LocalDate from = LocalDate.now().minusDays(30);
        LocalDate to = LocalDate.now();

        Meeting meeting = meeting("ART5-001", LocalDate.now());
        JournalRecord meetingEvent = journalEntry(meeting.id(), "MeetingRegistered", Instant.now().minus(1, ChronoUnit.DAYS));

        when(readJournal.findByEventTypesAndOccurredAtBetween(eq(List.of("RegistrationUnderReview", "RegistryRecordRegistered")), any(), any()))
                .thenReturn(List.of(journalEntry(RegistryIdentifier.generate(), "RegistrationUnderReview", Instant.now())));
        when(readJournal.findByEventTypesAndOccurredAtBetween(eq(List.of("MeetingRegistered")), any(), any()))
                .thenReturn(List.of(meetingEvent));
        when(findMeeting.findById(meeting.id())).thenReturn(Optional.of(meeting));

        ReportingService service = new ReportingService(listReviewQueue, findMeeting, readJournal);

        StatisticsReport report = service.generate(from, to);

        assertThat(report.submittedCount()).isEqualTo(1);
        assertThat(report.meetingsRecordedCount()).isEqualTo(1);
        assertThat(report.meetingsByAuthorityBody()).containsEntry("ART5-001", 1L);
    }

    /** Периодът са цели дни по софийско време — и през лятното (UTC+3), и през зимното (UTC+2). */
    @ParameterizedTest
    @CsvSource({
            "2026-07-01,2026-07-05,2026-06-30T21:00:00Z,2026-07-05T20:59:59Z",
            "2026-01-01,2026-01-05,2025-12-31T22:00:00Z,2026-01-05T21:59:59Z"})
    void statistics_cover_whole_sofia_days(LocalDate from, LocalDate to, Instant firstInside, Instant lastInside) {
        ReadJournal readJournal = mock(ReadJournal.class);
        List<JournalRecord> events = Stream.of(firstInside.minusSeconds(1), firstInside, lastInside, lastInside.plusSeconds(1))
                .map(at -> journalEntry(RegistryIdentifier.generate(), "RegistrationUnderReview", at))
                .toList();
        // Като заявката в М12: двете граници са включително.
        when(readJournal.findByEventTypesAndOccurredAtBetween(eq(List.of("RegistrationUnderReview", "RegistryRecordRegistered")), any(), any()))
                .thenAnswer(inv -> events.stream()
                        .filter(e -> !e.occurredAt().isBefore(inv.getArgument(1))
                                && !e.occurredAt().isAfter(inv.getArgument(2)))
                        .toList());
        ReportingService service = new ReportingService(mock(ListReviewQueue.class), mock(FindMeeting.class), readJournal);

        assertThat(service.generate(from, to).submittedCount()).isEqualTo(2);
    }

    /** Повторно подаване след указания и последвалото вписване не са нови подавания. */
    @Test
    void a_record_is_counted_as_submitted_once_in_the_period_of_its_first_submission() {
        ReadJournal readJournal = mock(ReadJournal.class);
        RegistryIdentifier earlier = RegistryIdentifier.generate();
        RegistryIdentifier inside = RegistryIdentifier.generate();
        when(readJournal.findByEventTypesAndOccurredAtBetween(
                eq(List.of("RegistrationUnderReview", "RegistryRecordRegistered")), any(), any())).thenReturn(List.of(
                journalEntry(earlier, "RegistrationUnderReview", Instant.parse("2026-06-20T10:00:00Z")),
                journalEntry(inside, "RegistrationUnderReview", Instant.parse("2026-07-02T10:00:00Z")),
                journalEntry(earlier, "RegistryRecordRegistered", Instant.parse("2026-07-03T10:00:00Z")),
                journalEntry(inside, "RegistryRecordRegistered", Instant.parse("2026-07-04T10:00:00Z"))));
        ReportingService service = new ReportingService(mock(ListReviewQueue.class), mock(FindMeeting.class), readJournal);

        assertThat(service.generate(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31)).submittedCount()).isEqualTo(1);
    }

    @Test
    void contact_counts_include_both_end_dates_and_nothing_outside() {
        FindMeeting findMeeting = mock(FindMeeting.class);
        LocalDate from = LocalDate.of(2026, 7, 1);
        LocalDate to = LocalDate.of(2026, 7, 5);
        List<Meeting> meetings = Stream.of(from.minusDays(1), from, to, to.plusDays(1))
                .map(date -> meetingWithAttendees("ART5-001", date,
                        new Attendee("Иван Иванов", "ivan@example.bg", Optional.empty(), Optional.of("РИ-2026-000001")),
                        new Attendee("Мария Петрова", "maria@example.bg", Optional.empty(), Optional.of("РИ-2026-000001"))))
                .toList();
        when(findMeeting.findAll()).thenReturn(meetings);
        ReportingService service = new ReportingService(mock(ListReviewQueue.class), findMeeting, mock(ReadJournal.class));

        assertThat(service.contactCounts(from, to)).singleElement()
                .extracting(ContactCountReport::meetingCount).isEqualTo(2L);
    }

    @Test
    void a_period_that_ends_before_it_starts_is_rejected() {
        ReportingService service = new ReportingService(mock(ListReviewQueue.class), mock(FindMeeting.class),
                mock(ReadJournal.class));
        LocalDate day = LocalDate.of(2026, 7, 5);

        assertThatThrownBy(() -> service.generate(day, day.minusDays(1))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.contactCounts(day, day.minusDays(1))).isInstanceOf(DomainException.class);
    }

    @Test
    void late_meetings_detects_meetings_recorded_after_three_day_window() {
        ListReviewQueue listReviewQueue = mock(ListReviewQueue.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        LocalDate meetingDate = LocalDate.now().minus(10, ChronoUnit.DAYS);
        Meeting lateMeeting = meeting("ART5-001", meetingDate);
        Instant recordedAt = meetingDate.atStartOfDay(ZoneOffset.UTC).toInstant().plus(6, ChronoUnit.DAYS);

        when(findMeeting.findAll()).thenReturn(List.of(lateMeeting));
        when(readJournal.readChain(lateMeeting.id())).thenReturn(List.of(
                journalEntry(lateMeeting.id(), "MeetingRegistered", recordedAt)));

        ReportingService service = new ReportingService(listReviewQueue, findMeeting, readJournal);

        List<LateMeetingReport> late = service.lateMeetings();

        assertThat(late).hasSize(1);
        assertThat(late.get(0).meetingNumber()).isEqualTo(lateMeeting.meetingNumber().value());
    }

    /** Среща в сряда: 3-тият ден е събота, затова срокът изтича в края на понеделника. */
    @ParameterizedTest
    @CsvSource({"2026-11-09T21:59:00Z, 0", "2026-11-09T22:30:00Z, 1"})
    void late_meeting_deadline_ends_with_the_first_working_day(Instant recordedAt, int expected) {
        FindMeeting findMeeting = mock(FindMeeting.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        Meeting meeting = meeting("ART5-001", LocalDate.of(2026, 11, 4));
        when(findMeeting.findAll()).thenReturn(List.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", recordedAt)));

        assertThat(new ReportingService(mock(ListReviewQueue.class), findMeeting, readJournal).lateMeetings())
                .hasSize(expected);
    }

    @Test
    void contact_counts_and_attendees_without_registration_number() {
        ListReviewQueue listReviewQueue = mock(ListReviewQueue.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        LocalDate today = LocalDate.now();
        Meeting meeting1 = meetingWithAttendees("ART5-001", today,
                new Attendee("Иван Иванов", "ivan@example.bg", Optional.empty(), Optional.of("РИ-2026-000001")),
                new Attendee("Друго лице", "other@example.bg", Optional.empty(), Optional.empty()));

        when(findMeeting.findAll()).thenReturn(List.of(meeting1));

        ReportingService service = new ReportingService(listReviewQueue, findMeeting, readJournal);

        List<ContactCountReport> counts = service.contactCounts(today.minusDays(1), today.plusDays(1));
        List<AttendeeWithoutRegistrationNumber> withoutNumber = service.attendeesWithoutRegistrationNumber();

        assertThat(counts).extracting(ContactCountReport::registrationNumber).containsExactly("РИ-2026-000001");
        assertThat(withoutNumber).hasSize(1);
        assertThat(withoutNumber.get(0).fullName()).isEqualTo("Друго лице");
    }

    private static Meeting meeting(String authorityBodyCode, LocalDate meetingDate) {
        return meetingWithAttendees(authorityBodyCode, meetingDate);
    }

    private static Meeting meetingWithAttendees(String authorityBodyCode, LocalDate meetingDate, Attendee... attendees) {
        Meeting.Submission submission = Meeting.submit(authorityBodyCode, MeetingNumber.format(2026, 1), Optional.empty(),
                meetingDate, List.of(new OfficialAttendee("Петър Петров", "директор")), List.of(attendees),
                "Тема на срещата", new DraftActReference(Optional.empty(), Optional.empty()), Optional.empty(), ACTOR);
        return submission.meeting();
    }

    private static JournalRecord journalEntry(RegistryIdentifier aggregateId, String eventType, Instant occurredAt) {
        return JournalRecord.restore(UUID.randomUUID(), aggregateId, eventType, "{}", ACTOR, occurredAt,
                QualifiedTimestamp.mock(occurredAt), null, "hash");
    }
}
