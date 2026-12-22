package bg.bulnao.trbg.m04.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.event.MeetingAmended;
import bg.bulnao.trbg.m04.domain.event.MeetingCancelled;
import bg.bulnao.trbg.m04.domain.event.MeetingRegistered;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Среща на орган по чл. 5 с представител на интереси — агрегатен корен на М04.
 * За разлика от М01 няма многоетапен работен процес: номерът се присвоява
 * веднага при подаване (чл. 10, ал. 2 от Наредбата); единствената по-нататъшна
 * промяна на състоянието е корекция в 3-дневния прозорец (чл. 10, ал. 3),
 * чийто краен срок се преценява от приложния слой чрез журнала на М12 (виж
 * {@code MeetingService}), не тук.
 */
public final class Meeting {

    private final RegistryIdentifier id;
    private final String authorityBodyCode;
    private final MeetingNumber meetingNumber;
    private Optional<MeetingNumber> previousMeetingNumber;
    private LocalDate meetingDate;
    private List<OfficialAttendee> officialAttendees;
    private List<Attendee> attendees;
    private String topic;
    private DraftActReference draftActReference;
    private Optional<String> desiredImpact;

    private Meeting(RegistryIdentifier id, String authorityBodyCode, MeetingNumber meetingNumber,
                     Optional<MeetingNumber> previousMeetingNumber, LocalDate meetingDate,
                     List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                     DraftActReference draftActReference, Optional<String> desiredImpact) {
        this.id = Objects.requireNonNull(id, "id");
        this.authorityBodyCode = Objects.requireNonNull(authorityBodyCode, "authorityBodyCode");
        this.meetingNumber = Objects.requireNonNull(meetingNumber, "meetingNumber");
        this.previousMeetingNumber = previousMeetingNumber == null ? Optional.empty() : previousMeetingNumber;
        this.meetingDate = requireNotFuture(meetingDate);
        this.officialAttendees = List.copyOf(officialAttendees);
        this.attendees = List.copyOf(attendees);
        this.topic = Objects.requireNonNull(topic, "topic");
        this.draftActReference = Objects.requireNonNull(draftActReference, "draftActReference");
        this.desiredImpact = desiredImpact == null ? Optional.empty() : desiredImpact;
    }

    /**
     * Вписване на нова среща (чл. 10, ал. 1-2 от Наредбата). Номерът се
     * генерира от извикващия (application слой, чрез {@code MeetingNumberGenerator})
     * преди повикването — присвояването тук е само записване в агрегата.
     */
    public static Submission submit(String authorityBodyCode, MeetingNumber meetingNumber,
                                     Optional<MeetingNumber> previousMeetingNumber, LocalDate meetingDate,
                                     List<OfficialAttendee> officialAttendees, List<Attendee> attendees,
                                     String topic, DraftActReference draftActReference,
                                     Optional<String> desiredImpact, Actor actor) {
        Meeting meeting = new Meeting(RegistryIdentifier.generate(), authorityBodyCode, meetingNumber,
                previousMeetingNumber, meetingDate, officialAttendees, attendees, topic, draftActReference, desiredImpact);
        MeetingRegistered event = new MeetingRegistered(
                UUID.randomUUID(), meeting.id, Instant.now(), actor, meetingNumber.value());
        return new Submission(meeting, event);
    }

    /**
     * Възстановяване от съхранено състояние (адаптера за персистентност).
     * Не проверява 3-дневния прозорец — това е отговорност на application слоя.
     */
    public static Meeting restore(RegistryIdentifier id, String authorityBodyCode, MeetingNumber meetingNumber,
                                   Optional<MeetingNumber> previousMeetingNumber, LocalDate meetingDate,
                                   List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                                   DraftActReference draftActReference, Optional<String> desiredImpact) {
        return new Meeting(id, authorityBodyCode, meetingNumber, previousMeetingNumber, meetingDate,
                officialAttendees, attendees, topic, draftActReference, desiredImpact);
    }

    /**
     * Корекция на подадената информация. Извикващият (application слой) трябва
     * да е проверил, че сме в 3-дневния прозорец по чл. 10, ал. 3, преди да
     * извика този метод — тук не се прави повторна проверка (нужен е достъп до
     * журнала на М12, недостъпен от домейн слоя).
     */
    public MeetingAmended amend(LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                                 List<Attendee> attendees, String topic, DraftActReference draftActReference,
                                 Optional<String> desiredImpact, Optional<MeetingNumber> previousMeetingNumber,
                                 Actor actor) {
        this.previousMeetingNumber = previousMeetingNumber == null ? Optional.empty() : previousMeetingNumber;
        this.meetingDate = requireNotFuture(meetingDate);
        this.officialAttendees = List.copyOf(officialAttendees);
        this.attendees = List.copyOf(attendees);
        this.topic = Objects.requireNonNull(topic, "topic");
        this.draftActReference = Objects.requireNonNull(draftActReference, "draftActReference");
        this.desiredImpact = desiredImpact == null ? Optional.empty() : desiredImpact;
        return new MeetingAmended(UUID.randomUUID(), id, Instant.now(), actor);
    }

    /**
     * Оттегляне на грешно подадена среща (чл. 10, ал. 3 от Наредбата, същият
     * 3-дневен прозорец като {@link #amend}). Извикващият (application слой)
     * трябва да е проверил прозореца, преди да извика този метод — виж
     * javadoc на {@link #amend}. Самото заличаване на записа от проекцията
     * е отговорност на repository-то (application слой), не тук.
     */
    public MeetingCancelled cancel(String reason, Actor actor) {
        return new MeetingCancelled(UUID.randomUUID(), id, Instant.now(), actor, reason);
    }

    private static final ZoneId SOFIA_ZONE = ZoneId.of("Europe/Sofia");

    /** Датата на срещата не може да е в бъдещето — срещата се протоколира след провеждането ѝ.
     * Изрично Europe/Sofia (не JVM default zone) — виж код ревюто от 2026-09-05: контейнер,
     * вървящ в UTC, би отхвърлил валидна днешна дата, подадена късно вечерта софийско време. */
    private static LocalDate requireNotFuture(LocalDate meetingDate) {
        Objects.requireNonNull(meetingDate, "meetingDate");
        if (meetingDate.isAfter(LocalDate.now(SOFIA_ZONE))) {
            throw new DomainException("Датата на срещата не може да бъде в бъдещето.");
        }
        return meetingDate;
    }

    public RegistryIdentifier id() { return id; }
    public String authorityBodyCode() { return authorityBodyCode; }
    public MeetingNumber meetingNumber() { return meetingNumber; }
    public Optional<MeetingNumber> previousMeetingNumber() { return previousMeetingNumber; }
    public LocalDate meetingDate() { return meetingDate; }
    public List<OfficialAttendee> officialAttendees() { return officialAttendees; }
    public List<Attendee> attendees() { return attendees; }
    public String topic() { return topic; }
    public DraftActReference draftActReference() { return draftActReference; }
    public Optional<String> desiredImpact() { return desiredImpact; }

    /** Резултат от {@link #submit}: новата среща + първото ѝ журнално събитие. */
    public record Submission(Meeting meeting, MeetingRegistered event) {
    }
}
