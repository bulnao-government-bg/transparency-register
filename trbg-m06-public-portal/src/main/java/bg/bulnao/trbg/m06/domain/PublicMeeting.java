package bg.bulnao.trbg.m06.domain;

import bg.bulnao.trbg.m04.domain.OfficialAttendee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Публичен изглед на среща от календара на М04 — веригата се навигира чрез
 * {@code previousMeetingNumber}. {@code linkedDraftActs} са проектите на актове,
 * обвързани с тази среща по чл. 11 от Наредбата (от М05); празен списък = няма обвързани.
 */
public record PublicMeeting(String meetingNumber, Optional<String> previousMeetingNumber, String authorityBodyCode,
                             LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                             List<PublicAttendee> attendees, String topic,
                             Optional<String> nationalAssemblySignature, Optional<String> pokConsultationNumber,
                             Optional<String> desiredImpact, List<PublicLinkedDraftAct> linkedDraftActs) {
}
