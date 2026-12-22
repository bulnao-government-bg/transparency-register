package bg.bulnao.trbg.m05.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.domain.MeetingLink;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DraftActRepository {

    /** Записва СОБСТВЕНИТЕ полета на проекта (тип/идентификатор/заглавие/линк/институция) —
     * НЕ връзките към срещи, виж {@link #linkMeeting}/{@link #unlinkMeeting}. */
    void save(DraftAct draftAct);

    Optional<DraftAct> findById(RegistryIdentifier id);

    List<DraftAct> findByLinkedMeetingNumber(MeetingNumber meetingNumber);

    /** Номерата на всички срещи с поне един обвързан проект (една заявка). */
    java.util.Set<String> linkedMeetingNumbers();

    List<DraftAct> findAll();

    List<DraftAct> findByAuthorityBodyCode(String authorityBodyCode);

    /** Добавя ред в draft_act_meeting_link (many-to-many) — идемпотентно (заменя, ако вече
     * съществува). */
    void linkMeeting(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Instant linkedAt);

    void unlinkMeeting(RegistryIdentifier draftActId, MeetingNumber meetingNumber);

    /** Моментът на свързване на КОНКРЕТНАТА двойка проект+среща — за 3-дневния прозорец за
     * разкачане (виж DraftActService#unlink). {@code Optional.empty()} и когато връзката липсва,
     * и когато е мигрирана от старата схема без известен момент (виж V29) — и в двата случая
     * разкачането не се ограничава по време. */
    Optional<Instant> findLinkedAt(RegistryIdentifier draftActId, MeetingNumber meetingNumber);

    /** Всички свързани срещи на проекта с момента на свързване — за модала „Обвързани проекти"
     * и back-office разкачането. */
    List<MeetingLink> findLinkedMeetings(RegistryIdentifier draftActId);
}
