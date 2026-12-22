package bg.bulnao.trbg.m04.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindMyRegistryRecords;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;
import bg.bulnao.trbg.m04.port.in.AmendMeeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m04.port.in.SubmitMeeting;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MeetingControllerTest {

    @Test
    void filterByRegistrationNumbers_keeps_only_meetings_with_a_matching_attendee() {
        Meeting withMatch = meetingWithAttendeeRegistrationNumber("РИ-2026-000001");
        Meeting withOtherRegistrationNumber = meetingWithAttendeeRegistrationNumber("РИ-2026-000002");
        Meeting withoutRegistrationNumber = meetingWithAttendeeRegistrationNumber(null);

        List<Meeting> result = MeetingController.filterByRegistrationNumbers(
                List.of(withMatch, withOtherRegistrationNumber, withoutRegistrationNumber),
                Set.of("РИ-2026-000001"));

        assertThat(result).containsExactly(withMatch);
    }

    @Test
    void filterByRegistrationNumbers_returns_empty_when_no_registration_numbers_accessible() {
        Meeting meeting = meetingWithAttendeeRegistrationNumber("РИ-2026-000001");

        List<Meeting> result = MeetingController.filterByRegistrationNumbers(List.of(meeting), Set.of());

        assertThat(result).isEmpty();
    }

    @AfterEach
    void clearSession() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void a_self_signup_user_cannot_open_a_meeting_they_did_not_attend() {
        Meeting foreign = meetingWithAttendeeRegistrationNumber("РИ-2026-000002");
        MeetingController controller = controllerFor(foreign);
        login(Actor.Role.INTEREST_REPRESENTATIVE, null);

        assertThat(controller.findById(foreign.id().toString()).getStatusCode().value()).isEqualTo(404);
        assertThat(controller.findByNumber(foreign.meetingNumber().value()).getStatusCode().value()).isEqualTo(404);
        assertThat(controller.list("ART5-001")).isEmpty();
        assertThat(controller.list(null)).isEmpty();
    }

    @Test
    void a_self_signup_user_sees_their_own_meeting_without_emails() {
        Meeting own = meetingWithAttendeeRegistrationNumber(MY_NUMBER);
        MeetingController controller = controllerFor(own);
        login(Actor.Role.INTEREST_REPRESENTATIVE, null);

        assertThat(emails(controller.findById(own.id().toString()).getBody())).containsExactly((String) null);
        assertThat(emails(controller.findByNumber(own.meetingNumber().value()).getBody())).containsExactly((String) null);
        assertThat(controller.list("ART5-001")).singleElement()
                .satisfies(r -> assertThat(emails(r)).containsExactly((String) null));
    }

    @Test
    void attendee_emails_are_visible_only_to_the_institution_that_recorded_the_meeting() {
        Meeting meeting = meetingWithAttendeeRegistrationNumber(null);
        MeetingController controller = controllerFor(meeting);

        login(Actor.Role.CALENDAR_USER, "ART5-001");
        assertThat(emails(controller.findById(meeting.id().toString()).getBody())).containsExactly("maria@example.bg");

        login(Actor.Role.CALENDAR_USER, "ART5-999");
        assertThat(emails(controller.findByNumber(meeting.meetingNumber().value()).getBody())).containsExactly((String) null);
    }

    private static final String MY_NUMBER = "2600000000000001";

    /** Контролер над една среща; текущият потребител има достъп до партидата {@link #MY_NUMBER}. */
    private static MeetingController controllerFor(Meeting meeting) {
        FindMeeting find = mock(FindMeeting.class);
        when(find.findById(meeting.id())).thenReturn(Optional.of(meeting));
        when(find.registeredAt(meeting.id())).thenReturn(Optional.of(Instant.parse("2026-08-02T10:00:00Z")));
        when(find.findByMeetingNumber(meeting.meetingNumber())).thenReturn(Optional.of(meeting));
        when(find.findByAuthorityBodyCode("ART5-001")).thenReturn(List.of(meeting));
        when(find.findAll()).thenReturn(List.of(meeting));
        RegistryRecord record = mock(RegistryRecord.class);
        when(record.registrationNumber()).thenReturn(Optional.of(RegistrationNumber.of(MY_NUMBER)));
        FindMyRegistryRecords mine = mock(FindMyRegistryRecords.class);
        when(mine.findAccessibleBy(any(), any())).thenReturn(List.of(record));
        return new MeetingController(mock(SubmitMeeting.class), mock(AmendMeeting.class), find, mine);
    }

    private static void login(Actor.Role role, String authorityBodyCode) {
        TrbgUserDetails user = mock(TrbgUserDetails.class);
        when(user.actor()).thenReturn(new Actor.Person("test", role));
        when(user.accountId()).thenReturn(UUID.randomUUID());
        when(user.personIdentifier()).thenReturn("test");
        when(user.authorityBodyCode()).thenReturn(authorityBodyCode);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static List<String> emails(MeetingController.MeetingResponse response) {
        return response.attendees().stream().map(Attendee::email).toList();
    }

    private static Meeting meetingWithAttendeeRegistrationNumber(String registrationNumber) {
        Attendee attendee = new Attendee("Мария Георгиева", "maria@example.bg", Optional.empty(),
                Optional.ofNullable(registrationNumber));
        return Meeting.restore(RegistryIdentifier.generate(), "ART5-001", MeetingNumber.format(2026, 1),
                Optional.empty(), LocalDate.of(2026, 8, 1),
                List.of(new OfficialAttendee("Иван Петров", "директор")), List.of(attendee),
                "Обсъждане на проект на наредба",
                new DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.empty());
    }
}
