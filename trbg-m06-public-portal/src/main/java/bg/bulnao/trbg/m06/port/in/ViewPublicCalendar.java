package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.m06.domain.PagedResult;
import bg.bulnao.trbg.m06.domain.PublicMeeting;

import java.util.List;
import java.util.Optional;

/** Публичен изглед на календарите за срещи на органите по чл. 5 (чл. 18, ал. 1 ЗППИ). */
public interface ViewPublicCalendar {

    /** Календар на орган с филтри, подредба и страници — детайлите (обвързани проекти) се
     * зареждат само за срещите на страницата. */
    PagedResult<PublicMeeting> searchMeetings(MeetingSearchCriteria criteria, int page, int size);

    Optional<PublicMeeting> meetingByNumber(String meetingNumber);

    /** Цялата верига от свързани срещи по същия въпрос (чл. 10, ал. 1, т. 5 от Наредбата), в хронологичен ред. */
    List<PublicMeeting> meetingChain(String meetingNumber);

    /** Срещите, в които е участвал даден вписан представител на интереси. */
    List<PublicMeeting> meetingsForRegistrationNumber(String registrationNumber);

    /** Пълният списък на протоколираните срещи — за обемно/машинночетимо предоставяне (М07). */
    List<PublicMeeting> allMeetings();
}
