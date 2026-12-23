package bg.bulnao.trbg.m04.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.out.MeetingNumberGenerator;
import bg.bulnao.trbg.m04.port.out.MeetingRepository;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MeetingServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    @Test
    void submit_assigns_number_saves_and_journals() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        MeetingNumber number = MeetingNumber.format(2026, 1);
        when(numberGenerator.next()).thenReturn(number);

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        MeetingNumber result = service.submit("ART5-001", LocalDate.of(2026, 8, 1),
                List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty())),
                "Обсъждане на проект на наредба",
                new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа за облекчен режим"), Optional.empty(), ACTOR);

        assertThat(result).isEqualTo(number);
        verify(repository).save(any());
        verify(journal).append(any(), any());
    }

    @Test
    void submit_rejects_attendee_number_of_record_deregistered_before_meeting_date() {
        var findRegistryRecord = mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class);
        var record = mock(bg.bulnao.trbg.m01.domain.RegistryRecord.class);
        when(findRegistryRecord.findByRegistrationNumber("2605000010000017")).thenReturn(Optional.of(record));
        when(record.wasRegisteredOn(LocalDate.of(2026, 8, 1))).thenReturn(false);
        when(record.deregisteredAt()).thenReturn(Optional.of(Instant.parse("2026-07-01T10:00:00Z")));
        MeetingService service = new MeetingService(mock(MeetingRepository.class), mock(MeetingNumberGenerator.class),
                mock(AppendJournalEntry.class), mock(ReadJournal.class), mock(MeetingNotifier.class), findRegistryRecord);

        assertThatThrownBy(() -> service.submit("ART5-001", LocalDate.of(2026, 8, 1),
                List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.of("2605000010000017"))),
                "Тема", new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа"), Optional.empty(), ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("заличено на 01.07.2026");
    }

    @Test
    void submit_rejects_attendee_without_email() {
        MeetingService service = new MeetingService(mock(MeetingRepository.class), mock(MeetingNumberGenerator.class),
                mock(AppendJournalEntry.class), mock(ReadJournal.class), mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        assertThatThrownBy(() -> service.submit("ART5-001", LocalDate.of(2026, 8, 1),
                List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", " ", Optional.empty(), Optional.empty())),
                "Тема", new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа"), Optional.empty(), ACTOR))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("е-пощата са задължителни");
    }

    @Test
    void a_meeting_without_the_required_content_is_refused_on_submit_and_on_amend() {
        MeetingRepository repository = mock(MeetingRepository.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", Instant.now())));
        MeetingService service = new MeetingService(repository, mock(MeetingNumberGenerator.class),
                mock(AppendJournalEntry.class), readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));
        LocalDate date = LocalDate.of(2026, 8, 1);
        var officials = meeting.officialAttendees();
        var attendees = meeting.attendees();
        var act = meeting.draftActReference();
        var impact = Optional.of("подкрепа");

        assertRefused("Датата", () -> service.submit("A", null, officials, attendees, "Тема", act, impact, Optional.empty(), ACTOR));
        assertRefused("длъжност", () -> service.submit("A", date, null, attendees, "Тема", act, impact, Optional.empty(), ACTOR));
        assertRefused("длъжност", () -> service.submit("A", date, List.of(new OfficialAttendee("Иван Петров", " ")),
                attendees, "Тема", act, impact, Optional.empty(), ACTOR));
        assertRefused("представител на интереси", () -> service.submit("A", date, officials, List.of(), "Тема", act, impact, Optional.empty(), ACTOR));
        assertRefused("Темата", () -> service.submit("A", date, officials, attendees, " ", act, impact, Optional.empty(), ACTOR));
        assertRefused("въздействие", () -> service.submit("A", date, officials, attendees, "Тема", act, Optional.of(""), Optional.empty(), ACTOR));
        assertRefused("Темата", () -> service.amend(meeting.id(), date, officials, attendees, null, act, impact, Optional.empty(), ACTOR));
        verify(repository, never()).save(any());
    }

    private static void assertRefused(String message, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(DomainException.class).hasMessageContaining(message);
    }

    @Test
    void amend_within_three_day_window_succeeds() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", Instant.now().minus(1, ChronoUnit.DAYS))));

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        service.amend(meeting.id(), LocalDate.of(2026, 8, 2), meeting.officialAttendees(), meeting.attendees(),
                "Актуализирана тема", meeting.draftActReference(), Optional.of("подкрепа"), Optional.empty(), ACTOR);

        verify(repository).save(meeting);
        verify(journal).append(any(), any());
    }

    /** Срокът изтича в края на третия ден, не 72 часа след вписването. */
    @Test
    void amend_is_allowed_until_the_end_of_the_third_day() {
        MeetingRepository repository = mock(MeetingRepository.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        var sofia = java.time.ZoneId.of("Europe/Sofia");
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(journalEntry(meeting.id(), "MeetingRegistered",
                LocalDate.now(sofia).minusDays(3).atStartOfDay(sofia).plusMinutes(1).toInstant())));
        MeetingService service = new MeetingService(repository, mock(MeetingNumberGenerator.class),
                mock(AppendJournalEntry.class), readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        service.amend(meeting.id(), LocalDate.of(2026, 8, 2), meeting.officialAttendees(), meeting.attendees(),
                "Актуализирана тема", meeting.draftActReference(), Optional.of("подкрепа"), Optional.empty(), ACTOR);

        verify(repository).save(meeting);
    }

    @Test
    void amend_after_three_day_window_throws() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", Instant.now().minus(6, ChronoUnit.DAYS))));

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        assertThatThrownBy(() -> service.amend(meeting.id(), LocalDate.of(2026, 8, 2), meeting.officialAttendees(),
                meeting.attendees(), "Актуализирана тема", meeting.draftActReference(), Optional.of("подкрепа"),
                Optional.empty(), ACTOR))
                .isInstanceOf(bg.bulnao.trbg.m04.domain.CorrectionWindowExpiredException.class);

        verify(journal, never()).append(any(), any());
    }

    @Test
    void cancel_within_three_day_window_deletes_and_journals() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", Instant.now().minus(1, ChronoUnit.DAYS))));

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        service.cancel(meeting.id(), "грешно подадена", ACTOR);

        verify(repository).delete(meeting.id());
        verify(journal).append(any(), any());
    }

    @Test
    void cancel_after_three_day_window_throws() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        Meeting meeting = meeting();
        when(repository.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(readJournal.readChain(meeting.id())).thenReturn(List.of(
                journalEntry(meeting.id(), "MeetingRegistered", Instant.now().minus(6, ChronoUnit.DAYS))));

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));

        assertThatThrownBy(() -> service.cancel(meeting.id(), "грешно подадена", ACTOR))
                .isInstanceOf(DomainException.class);

        verify(repository, never()).delete(any());
        verify(journal, never()).append(any(), any());
    }

    @Test
    void submit_rejects_meeting_date_in_the_future() {
        MeetingRepository repository = mock(MeetingRepository.class);
        MeetingNumberGenerator numberGenerator = mock(MeetingNumberGenerator.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        when(numberGenerator.next()).thenReturn(MeetingNumber.format(2026, 1));

        MeetingService service = new MeetingService(repository, numberGenerator, journal, readJournal, mock(MeetingNotifier.class),
                mock(bg.bulnao.trbg.m01.port.in.FindRegistryRecord.class));
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        assertThatThrownBy(() -> service.submit("ART5-001", tomorrow,
                List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty())),
                "Обсъждане на проект на наредба",
                new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа"), Optional.empty(), ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).save(any());
    }

    private static Meeting meeting() {
        Meeting.Submission submission = Meeting.submit("ART5-001", MeetingNumber.format(2026, 1), Optional.empty(),
                LocalDate.of(2026, 8, 1), List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty())),
                "Обсъждане на проект на наредба",
                new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа"), ACTOR);
        return submission.meeting();
    }

    private static JournalRecord journalEntry(RegistryIdentifier aggregateId, String eventType, Instant occurredAt) {
        return JournalRecord.restore(UUID.randomUUID(), aggregateId, eventType, "{}", ACTOR, occurredAt,
                QualifiedTimestamp.mock(occurredAt), null, "hash");
    }
}
