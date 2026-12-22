package bg.bulnao.trbg.m05.application;

import bg.bulnao.trbg.m04.application.MeetingNotifier;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.port.out.DraftActRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DraftActServiceTest {

    private static final Actor.Person ACTOR = new Actor.Person("calendar-user-1", Actor.Role.CALENDAR_USER);
    private static final Actor.Person ADMIN = new Actor.Person("admin-1", Actor.Role.ADMINISTRATOR);
    private static final String AUTHORITY_BODY = "ART5-001";

    private final MeetingNotifier notifier = mock(MeetingNotifier.class);

    @Test
    void register_saves_and_journals() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        RegistryIdentifier id = service.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);

        assertThat(id).isNotNull();
        verify(repository).save(any());
        verify(journal).append(any(), any());
    }

    @Test
    void link_existing_meeting_saves_link_row_and_journals() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        Meeting meeting = meeting();

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(findMeeting.findByMeetingNumber(meeting.meetingNumber())).thenReturn(Optional.of(meeting));

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        service.link(draftAct.id(), meeting.meetingNumber(), ACTOR);

        assertThat(draftAct.linkedMeetingNumbers()).containsExactly(meeting.meetingNumber());
        verify(repository).linkMeeting(eq(draftAct.id()), eq(meeting.meetingNumber()), any(Instant.class));
        verify(journal).append(any(), any());
        verify(notifier).draftActLinkChanged(meeting, true, draftAct.id(), "54-354-01-1",
                "https://parliament.bg/bg/bills/54-354-01-1", ACTOR);
    }

    @Test
    void link_unknown_meeting_throws_without_journaling() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        MeetingNumber unknown = MeetingNumber.format(2026, 99);

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(findMeeting.findByMeetingNumber(unknown)).thenReturn(Optional.empty());

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        assertThatThrownBy(() -> service.link(draftAct.id(), unknown, ACTOR))
                .isInstanceOf(DomainException.class);

        verify(journal, never()).append(any(), any());
    }

    @Test
    void unlink_removes_link_row_within_window_and_journals() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        Meeting meeting = meeting();
        draftAct.linkMeeting(meeting.meetingNumber(), ACTOR);

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(repository.findLinkedAt(draftAct.id(), meeting.meetingNumber()))
                .thenReturn(Optional.of(Instant.now().minus(Duration.ofHours(1))));

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        service.unlink(draftAct.id(), meeting.meetingNumber(), ACTOR);

        assertThat(draftAct.linkedMeetingNumbers()).isEmpty();
        verify(repository).unlinkMeeting(draftAct.id(), meeting.meetingNumber());
        verify(journal, times(1)).append(any(), any());
    }

    @Test
    void unlink_is_allowed_until_the_end_of_the_third_day() {
        DraftActRepository repository = mock(DraftActRepository.class);
        DraftAct draftAct = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR).draftAct();
        Meeting meeting = meeting();
        draftAct.linkMeeting(meeting.meetingNumber(), ACTOR);
        var sofia = java.time.ZoneId.of("Europe/Sofia");
        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(repository.findLinkedAt(draftAct.id(), meeting.meetingNumber())).thenReturn(Optional.of(
                java.time.LocalDate.now(sofia).minusDays(3).atStartOfDay(sofia).plusMinutes(1).toInstant()));

        new DraftActService(repository, mock(FindMeeting.class), mock(AppendJournalEntry.class),
                mock(ReadJournal.class), notifier).unlink(draftAct.id(), meeting.meetingNumber(), ACTOR);

        verify(repository).unlinkMeeting(draftAct.id(), meeting.meetingNumber());
    }

    @Test
    void unlink_after_3_days_throws_for_non_admin() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        Meeting meeting = meeting();
        draftAct.linkMeeting(meeting.meetingNumber(), ACTOR);

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(repository.findLinkedAt(draftAct.id(), meeting.meetingNumber()))
                .thenReturn(Optional.of(Instant.now().minus(Duration.ofDays(6))));

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        assertThatThrownBy(() -> service.unlink(draftAct.id(), meeting.meetingNumber(), ACTOR))
                .isInstanceOf(DomainException.class);
        verify(repository, never()).unlinkMeeting(any(), any());
    }

    @Test
    void unlink_after_3_days_allowed_for_administrator() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        Meeting meeting = meeting();
        draftAct.linkMeeting(meeting.meetingNumber(), ACTOR);

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(repository.findLinkedAt(draftAct.id(), meeting.meetingNumber()))
                .thenReturn(Optional.of(Instant.now().minus(Duration.ofDays(6))));

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        service.unlink(draftAct.id(), meeting.meetingNumber(), ADMIN);

        assertThat(draftAct.linkedMeetingNumbers()).isEmpty();
        verify(repository).unlinkMeeting(draftAct.id(), meeting.meetingNumber());
    }

    @Test
    void unlink_not_linked_meeting_is_noop() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        DraftAct draftAct = submission.draftAct();
        MeetingNumber notLinked = MeetingNumber.format(2026, 42);

        when(repository.findById(draftAct.id())).thenReturn(Optional.of(draftAct));
        when(repository.findLinkedAt(draftAct.id(), notLinked)).thenReturn(Optional.empty());

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        service.unlink(draftAct.id(), notLinked, ACTOR);

        verify(repository, never()).unlinkMeeting(any(), any());
        verify(journal, never()).append(any(), any());
    }

    @Test
    void findByAuthorityBodyCode_delegates_to_repository() {
        DraftActRepository repository = mock(DraftActRepository.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        AppendJournalEntry journal = mock(AppendJournalEntry.class);
        ReadJournal readJournal = mock(ReadJournal.class);
        DraftAct.Submission submission = DraftAct.register("SIGNNA", Optional.of("54-354-01-1"), Optional.empty(),
                "https://parliament.bg/bg/bills/54-354-01-1", AUTHORITY_BODY, ACTOR);
        when(repository.findByAuthorityBodyCode(AUTHORITY_BODY)).thenReturn(List.of(submission.draftAct()));

        DraftActService service = new DraftActService(repository, findMeeting, journal, readJournal, notifier);

        assertThat(service.findByAuthorityBodyCode(AUTHORITY_BODY)).containsExactly(submission.draftAct());
    }

    private static Meeting meeting() {
        Meeting.Submission submission = Meeting.submit(AUTHORITY_BODY, MeetingNumber.format(2026, 1), Optional.empty(),
                LocalDate.of(2026, 8, 1), List.of(new OfficialAttendee("Иван Петров", "директор")),
                List.of(new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(), Optional.empty())),
                "Обсъждане на проект на наредба",
                new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.of("подкрепа"), ACTOR);
        return submission.meeting();
    }
}
