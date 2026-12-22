package bg.bulnao.trbg.m04.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Справки за срещи. Използва се и от М05 за извеждане на веригата от срещи
 * по даден въпрос (чл. 10, ал. 1, т. 5 от Наредбата) при показване на
 * законодателния отпечатък.
 */
public interface FindMeeting {

    Optional<Meeting> findById(RegistryIdentifier id);

    Optional<Meeting> findByMeetingNumber(MeetingNumber number);

    /** Всички следващи срещи, реферирали дадения номер като "предходен". */
    List<Meeting> findByPreviousMeetingNumber(MeetingNumber number);

    List<Meeting> findByAuthorityBodyCode(String authorityBodyCode);

    List<Meeting> findAll();

    /** Момент на вписване (журнален запис) — начало на 3-дневния прозорец за корекция
     * (чл. 10, ал. 3 от Наредбата). Ползва се за индикатора за срок в клиента. */
    Optional<Instant> registeredAt(RegistryIdentifier id);
}
