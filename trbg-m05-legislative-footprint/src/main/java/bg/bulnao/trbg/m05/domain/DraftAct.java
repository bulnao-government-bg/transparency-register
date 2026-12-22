package bg.bulnao.trbg.m05.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m05.domain.event.DraftActRegistered;
import bg.bulnao.trbg.m05.domain.event.MeetingLinkedToDraftAct;
import bg.bulnao.trbg.m05.domain.event.MeetingUnlinkedFromDraftAct;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Проект на акт — агрегатен корен на М05. Свързва данните по веригата
 * "проект на акт – срещи – представители" (чл. 9 ЗППИ; чл. 11 от Наредбата).
 * Връзката проект→срещи се пази тук ({@code linkedMeetingNumbers}); обратната
 * посока (среща→проекти) е заявка към хранилището
 * ({@code DraftActRepository#findByLinkedMeetingNumber}), не поле в М04 —
 * така двупосочността по чл. 11, ал. 2 е налична без М04 да знае за М05.
 *
 * <p>{@code actType} (код от ACTTYPE номенклатурата, М11) + {@code identifier} заменят
 * предишните две отделни незадължителни полета ({@code nationalAssemblySignature}/
 * {@code pokConsultationNumber}) — един избор ("Вид на акта") + едно общо поле, огледално на
 * модела вече ползван от М01/М04 за декларации/срещи (виж {@code DraftActRow.jsx} в
 * trbg-web-public). {@code registeredByAuthorityBodyCode} е органът по чл. 5, регистрирал
 * проекта — за институционален списък (виж {@code FindDraftActs#findByAuthorityBodyCode});
 * NULL за редове, мигрирани от старата схема, чийто собственик не е бил записван.
 */
public final class DraftAct {

    private final RegistryIdentifier id;
    private final String actType;
    private final Optional<String> identifier;
    private final Optional<String> title;
    private final String publicationUrl;
    private final String registeredByAuthorityBodyCode;
    private final List<MeetingNumber> linkedMeetingNumbers;

    private DraftAct(RegistryIdentifier id, String actType, Optional<String> identifier, Optional<String> title,
                      String publicationUrl, String registeredByAuthorityBodyCode,
                      List<MeetingNumber> linkedMeetingNumbers) {
        this.id = Objects.requireNonNull(id, "id");
        this.actType = Objects.requireNonNull(actType, "actType");
        this.identifier = identifier == null ? Optional.empty() : identifier;
        this.title = title == null ? Optional.empty() : title;
        this.publicationUrl = Objects.requireNonNull(publicationUrl, "publicationUrl");
        this.registeredByAuthorityBodyCode = registeredByAuthorityBodyCode;
        this.linkedMeetingNumbers = new ArrayList<>(linkedMeetingNumbers);
    }

    /** Регистриране на нов проект на акт (чл. 11, ал. 1 от Наредбата). */
    public static Submission register(String actType, Optional<String> identifier, Optional<String> title,
                                       String publicationUrl, String registeredByAuthorityBodyCode, Actor actor) {
        DraftAct draftAct = new DraftAct(RegistryIdentifier.generate(), actType, identifier, title, publicationUrl,
                registeredByAuthorityBodyCode, List.of());
        DraftActRegistered event = new DraftActRegistered(UUID.randomUUID(), draftAct.id, Instant.now(), actor,
                actType, identifier.orElse(null), publicationUrl, registeredByAuthorityBodyCode);
        return new Submission(draftAct, event);
    }

    /** Възстановяване от съхранено състояние (адаптера за персистентност). */
    public static DraftAct restore(RegistryIdentifier id, String actType, Optional<String> identifier,
                                    Optional<String> title, String publicationUrl,
                                    String registeredByAuthorityBodyCode, List<MeetingNumber> linkedMeetingNumbers) {
        return new DraftAct(id, actType, identifier, title, publicationUrl, registeredByAuthorityBodyCode,
                linkedMeetingNumbers);
    }

    /**
     * Отбелязване, че темата на дадена среща е станала част от съдържанието на
     * проекта (чл. 11, ал. 1 от Наредбата). Идемпотентно — повторно свързване
     * на вече свързан номер не създава дублиращ запис.
     */
    public Optional<MeetingLinkedToDraftAct> linkMeeting(MeetingNumber meetingNumber, Actor actor) {
        if (linkedMeetingNumbers.contains(meetingNumber)) {
            return Optional.empty();
        }
        linkedMeetingNumbers.add(meetingNumber);
        return Optional.of(new MeetingLinkedToDraftAct(UUID.randomUUID(), id, Instant.now(), actor, meetingNumber.value()));
    }

    /** Разкачване на грешно/погрешно свързана среща (корекция) — идемпотентно. Времевият
     * прозорец (3 дни от свързването) се проверява в application слоя (DraftActService), не тук —
     * изисква журнала (М12), недостъпен от домейн слоя. */
    public Optional<MeetingUnlinkedFromDraftAct> unlinkMeeting(MeetingNumber meetingNumber, Actor actor) {
        if (!linkedMeetingNumbers.remove(meetingNumber)) {
            return Optional.empty();
        }
        return Optional.of(new MeetingUnlinkedFromDraftAct(UUID.randomUUID(), id, Instant.now(), actor, meetingNumber.value()));
    }

    public RegistryIdentifier id() { return id; }
    public String actType() { return actType; }
    public Optional<String> identifier() { return identifier; }
    public Optional<String> title() { return title; }
    public String publicationUrl() { return publicationUrl; }
    public Optional<String> registeredByAuthorityBodyCode() { return Optional.ofNullable(registeredByAuthorityBodyCode); }
    public List<MeetingNumber> linkedMeetingNumbers() { return List.copyOf(linkedMeetingNumbers); }

    /** Резултат от {@link #register}: новият проект на акт + първото му журнално събитие. */
    public record Submission(DraftAct draftAct, DraftActRegistered event) {
    }
}
