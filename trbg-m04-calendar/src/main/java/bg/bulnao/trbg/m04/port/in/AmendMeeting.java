package bg.bulnao.trbg.m04.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.DraftActReference;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.domain.OfficialAttendee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Корекция на подадена среща — позволена само в 3-дневен срок от получаването
 * на уникалния номер (чл. 10, ал. 3 от Наредбата). Извън прозореца хвърля
 * {@link bg.bulnao.trbg.kernel.DomainException}; всяка успешна корекция е нов
 * журнален запис (проследима история), не презапис.
 */
public interface AmendMeeting {

    void amend(RegistryIdentifier meetingId, LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
               List<Attendee> attendees, String topic, DraftActReference draftActReference,
               Optional<String> desiredImpact, Optional<MeetingNumber> previousMeetingNumber, Actor actor);
}
