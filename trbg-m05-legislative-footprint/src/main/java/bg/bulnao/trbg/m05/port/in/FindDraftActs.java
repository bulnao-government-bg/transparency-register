package bg.bulnao.trbg.m05.port.in;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.domain.DraftActFootprint;
import bg.bulnao.trbg.m05.domain.MeetingLink;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Справки за проекти на актове, включително пълния отпечатък (проект + срещи,
 * заредени от М04) за визуализация от М06/М07.
 */
public interface FindDraftActs {

    Optional<DraftAct> findById(RegistryIdentifier id);

    /** Обратната посока на връзката проект↔срещи (чл. 11, ал. 2) — кои проекти реферират дадена среща. */
    List<DraftAct> findByLinkedMeetingNumber(MeetingNumber meetingNumber);

    /** Номерата на всички срещи с поне един обвързан проект — за филтъра „обвързан" в публичния
     * календар (М06) без заявка за всяка среща. */
    java.util.Set<String> linkedMeetingNumbers();

    /** Моментът на свързване проект↔среща (от {@code draft_act_meeting_link}, V29) — за публичния
     * изглед на среща (чл. 11 от Наредбата: „дата на обвързване"). */
    Optional<Instant> linkedAt(RegistryIdentifier draftActId, MeetingNumber meetingNumber);

    /** Свързаните срещи на проекта + момента на свързване — за модала „Обвързани проекти" в
     * самообслужването и за back-office разкачането (дали двойката е извън 3-дневния прозорец). */
    List<MeetingLink> linkedMeetings(RegistryIdentifier draftActId);

    Optional<DraftActFootprint> footprint(RegistryIdentifier draftActId);

    /** Пълният регистър, БЕЗ институционален филтър — за публичната визуализация (М06/М07,
     * чл. 9 ЗППИ); НЕ ползвайте за институционалния списък в самообслужването, виж
     * {@link #findByAuthorityBodyCode}. */
    List<DraftAct> findAll();

    /** Проекти, регистрирани от органа по чл. 5 с този код — институционалният списък в
     * самообслужването (експертите виждат общ пул на своята институция, не глобалния регистър).
     * За свързване акт↔среща (Q10 — глобален обхват през институции) frontend-ът ползва
     * {@link #findAll()} и филтрира клиентски, огледално на съществуващия
     * LinkPickerModal/pickerCandidates модел за срещи — не отделна search заявка тук. */
    List<DraftAct> findByAuthorityBodyCode(String authorityBodyCode);

    /** Моментът на регистриране — от журнала (М12), единственият източник на истина за "кога",
     * огледално на {@code FindMeeting#registeredAt} в М04. */
    Optional<Instant> registeredAt(RegistryIdentifier id);
}
