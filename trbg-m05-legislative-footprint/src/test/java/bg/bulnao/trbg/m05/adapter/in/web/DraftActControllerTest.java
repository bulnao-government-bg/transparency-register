package bg.bulnao.trbg.m05.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m05.port.in.LinkMeetingToDraftAct;
import bg.bulnao.trbg.m05.port.in.RegisterDraftAct;
import bg.bulnao.trbg.m05.port.in.UnlinkMeetingFromDraftAct;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DraftActControllerTest {

    private static final MeetingNumber NUMBER = MeetingNumber.format(2026, 1);
    private static final String ID = RegistryIdentifier.generate().toString();

    private final LinkMeetingToDraftAct link = mock(LinkMeetingToDraftAct.class);
    private final UnlinkMeetingFromDraftAct unlink = mock(UnlinkMeetingFromDraftAct.class);
    private final FindDraftActs acts = mock(FindDraftActs.class);
    private final FindMeeting meetings = mock(FindMeeting.class);
    private final DraftActController controller =
            new DraftActController(mock(RegisterDraftAct.class), link, unlink, acts, meetings);

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @EnumSource(value = Actor.Role.class, names = {"CALENDAR_USER", "INSTITUTION_ADMIN"})
    void an_institution_cannot_link_or_unlink_a_meeting_of_another_one(Actor.Role role) {
        meetingOf("B");
        actOf("C");
        login(role, "C");

        assertThatThrownBy(() -> link()).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> controller.unlinkMeeting(ID, NUMBER.value())).isInstanceOf(DomainException.class);
        verifyNoInteractions(link, unlink);
    }

    @Test
    void an_institution_links_its_own_meeting_to_an_act_of_another_one() {
        meetingOf("B");
        actOf("C");
        login(Actor.Role.CALENDAR_USER, "B");

        link();
        controller.unlinkMeeting(ID, NUMBER.value());

        verify(link).link(any(), any(), any());
        verify(unlink).unlink(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = Actor.Role.class, names = {"ADMINISTRATOR", "AUDIT_OFFICE_OFFICIAL"})
    void audit_office_staff_are_not_limited_to_an_institution(Actor.Role role) {
        meetingOf("B");
        login(role, null);

        controller.unlinkMeeting(ID, NUMBER.value());

        verify(unlink).unlink(any(), any(), any());
    }

    @Test
    void a_withdrawn_meeting_is_unlinked_only_by_the_owner_of_the_act() {
        when(meetings.findByMeetingNumber(NUMBER)).thenReturn(Optional.empty());
        actOf("C");

        login(Actor.Role.CALENDAR_USER, "B");
        assertThatThrownBy(() -> controller.unlinkMeeting(ID, NUMBER.value())).isInstanceOf(DomainException.class);

        login(Actor.Role.CALENDAR_USER, "C");
        controller.unlinkMeeting(ID, NUMBER.value());
        verify(unlink).unlink(any(), any(), any());
    }

    private void link() {
        controller.linkMeeting(ID, new DraftActController.LinkMeetingRequest(NUMBER.value()));
    }

    private void meetingOf(String authorityBodyCode) {
        Meeting meeting = mock(Meeting.class);
        when(meeting.authorityBodyCode()).thenReturn(authorityBodyCode);
        when(meetings.findByMeetingNumber(NUMBER)).thenReturn(Optional.of(meeting));
    }

    private void actOf(String authorityBodyCode) {
        DraftAct act = mock(DraftAct.class);
        when(act.registeredByAuthorityBodyCode()).thenReturn(Optional.of(authorityBodyCode));
        when(acts.findById(RegistryIdentifier.of(ID))).thenReturn(Optional.of(act));
    }

    private static void login(Actor.Role role, String authorityBodyCode) {
        TrbgUserDetails user = mock(TrbgUserDetails.class);
        when(user.actor()).thenReturn(new Actor.Person("test", role));
        when(user.authorityBodyCode()).thenReturn(authorityBodyCode);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
