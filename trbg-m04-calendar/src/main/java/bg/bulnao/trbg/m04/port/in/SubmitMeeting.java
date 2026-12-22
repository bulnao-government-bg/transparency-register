package bg.bulnao.trbg.m04.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Вписване на среща в 3-дневен срок от провеждането ѝ (чл. 9-10 от Наредбата).
 * Генерира и връща уникалния регистрационен номер веднага (чл. 10, ал. 2) —
 * няма етап на одобрение, за разлика от М01/М02.
 */
public interface SubmitMeeting {

    MeetingNumber submit(String authorityBodyCode, LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                          List<Attendee> attendees, String topic, DraftActReference draftActReference,
                          Optional<String> desiredImpact, Optional<MeetingNumber> previousMeetingNumber, Actor actor);
}
