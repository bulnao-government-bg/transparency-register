package bg.bulnao.trbg.m04.application;

import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m04.domain.*;
import bg.bulnao.trbg.m04.port.in.AmendMeeting;
import bg.bulnao.trbg.m04.port.in.CancelMeeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m04.port.in.SubmitMeeting;
import bg.bulnao.trbg.m04.port.out.MeetingNumberGenerator;
import bg.bulnao.trbg.m04.port.out.MeetingRepository;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Оркестрира срещите: заявка → присвояване на номер (М10.2) → запис в
 * проекцията → журнализация през М12. Корекцията (чл. 10, ал. 3) проверява
 * 3-дневния прозорец спрямо {@code MeetingRegistered} в журнала — прозорецът
 * не се съхранява като поле в проекцията (единственият източник на истина за
 * "откога" е журналът, същият принцип като при 7-дневните срокове в М03).
 */
@Service
public class MeetingService implements SubmitMeeting, AmendMeeting, CancelMeeting, FindMeeting {

    private static final String EVENT_TYPE_REGISTERED = "MeetingRegistered";
    static final int CORRECTION_WINDOW_DAYS = 3;

    private final MeetingRepository repository;
    private final MeetingNumberGenerator numberGenerator;
    private final AppendJournalEntry journal;
    private final ReadJournal readJournal;
    private final MeetingNotifier notifier;
    private final FindRegistryRecord findRegistryRecord;

    public MeetingService(MeetingRepository repository, MeetingNumberGenerator numberGenerator,
                           AppendJournalEntry journal, ReadJournal readJournal, MeetingNotifier notifier,
                           FindRegistryRecord findRegistryRecord) {
        this.findRegistryRecord = findRegistryRecord;
        this.repository = repository;
        this.numberGenerator = numberGenerator;
        this.journal = journal;
        this.readJournal = readJournal;
        this.notifier = notifier;
    }

    @Override
    @Transactional
    public MeetingNumber submit(String authorityBodyCode, LocalDate meetingDate,
                                 List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                                 DraftActReference draftActReference, Optional<String> desiredImpact,
                                 Optional<MeetingNumber> previousMeetingNumber, Actor actor) {
        requireComplete(meetingDate, officialAttendees, attendees, topic, desiredImpact);
        requireRegisteredAttendees(attendees, meetingDate);
        MeetingNumber number = numberGenerator.next();
        Meeting.Submission submission = Meeting.submit(authorityBodyCode, number, previousMeetingNumber, meetingDate,
                officialAttendees, attendees, topic, draftActReference, desiredImpact, actor);
        repository.save(submission.meeting());
        journal.append(submission.event(), PayloadJson.serialize(new MeetingPayload(submission.meeting())));
        notifier.registered(submission.meeting(), actor);
        return number;
    }

    @Override
    @Transactional
    public void amend(RegistryIdentifier meetingId, LocalDate meetingDate,
                       List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                       DraftActReference draftActReference, Optional<String> desiredImpact,
                       Optional<MeetingNumber> previousMeetingNumber, Actor actor) {
        Meeting meeting = repository.findById(meetingId)
                .orElseThrow(() -> new DomainException("Няма среща с идентификатор " + meetingId));

        Instant registeredAt = requireRegisteredAt(meetingId);
        if (Instant.now().isAfter(LegalDeadline.endOf(registeredAt, CORRECTION_WINDOW_DAYS))) {
            throw new CorrectionWindowExpiredException(
                    "Изтекъл е 3-дневният срок за корекция на среща %s (чл. 10, ал. 3 от Наредбата)."
                            .formatted(meeting.meetingNumber()));
        }

        requireComplete(meetingDate, officialAttendees, attendees, topic, desiredImpact);
        requireRegisteredAttendees(attendees, meetingDate);
        List<Attendee> attendeesBefore = meeting.attendees();
        var event = meeting.amend(meetingDate, officialAttendees, attendees, topic, draftActReference, desiredImpact,
                previousMeetingNumber, actor);
        repository.save(meeting);
        journal.append(event, PayloadJson.serialize(new MeetingPayload(meeting)));
        notifier.amended(meeting, attendeesBefore, actor);
    }

    @Override
    @Transactional
    public void cancel(RegistryIdentifier meetingId, String reason, Actor actor) {
        Meeting meeting = repository.findById(meetingId)
                .orElseThrow(() -> new DomainException("Няма среща с идентификатор " + meetingId));

        Instant registeredAt = requireRegisteredAt(meetingId);
        if (Instant.now().isAfter(LegalDeadline.endOf(registeredAt, CORRECTION_WINDOW_DAYS))) {
            throw new CorrectionWindowExpiredException(
                    "Изтекъл е 3-дневният срок за оттегляне на среща %s (чл. 10, ал. 3 от Наредбата)."
                            .formatted(meeting.meetingNumber()));
        }

        var event = meeting.cancel(reason, actor);
        journal.append(event, PayloadJson.serialize(new MeetingPayload(meeting)));
        repository.delete(meetingId);
        notifier.cancelled(meeting, reason, actor);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Meeting> findById(RegistryIdentifier id) {
        return repository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Meeting> findByMeetingNumber(MeetingNumber number) {
        return repository.findByMeetingNumber(number);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Meeting> findByPreviousMeetingNumber(MeetingNumber number) {
        return repository.findByPreviousMeetingNumber(number);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Meeting> findByAuthorityBodyCode(String authorityBodyCode) {
        return repository.findByAuthorityBodyCode(authorityBodyCode);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Meeting> findAll() {
        return repository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> registeredAt(RegistryIdentifier id) {
        List<JournalRecord> chain = readJournal.readChain(id);
        return chain.stream()
                .filter(entry -> entry.eventType().equals(EVENT_TYPE_REGISTERED))
                .map(JournalRecord::occurredAt)
                .max(Comparator.naturalOrder());
    }

    /** Задължителното съдържание по чл. 10, ал. 1 — същото, което иска формата (NewMeetingPage.jsx), но и за
     * партньорския API. Тук, а не в {@link Meeting}: вече записани непълни срещи трябва да се четат. */
    private static void requireComplete(LocalDate meetingDate, List<OfficialAttendee> officialAttendees,
                                         List<Attendee> attendees, String topic, Optional<String> desiredImpact) {
        if (meetingDate == null) {
            throw new DomainException("Датата на срещата е задължителна.");
        }
        if (officialAttendees == null || officialAttendees.stream().anyMatch(o -> isBlank(o.fullName()))
                || officialAttendees.stream().allMatch(o -> isBlank(o.position()))) {
            throw new DomainException("Посочете поне един участник от страна на институцията с имена и длъжност.");
        }
        if (attendees == null || attendees.isEmpty()) {
            throw new DomainException("Посочете поне един представител на интереси или друг присъствал.");
        }
        if (isBlank(topic)) {
            throw new DomainException("Темата на срещата е задължителна.");
        }
        if (desiredImpact == null || desiredImpact.filter(d -> !d.isBlank()).isEmpty()) {
            throw new DomainException("Желаното въздействие е задължително.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Номерът на РИ трябва да е на партида, вписана към датата на срещата — важи и за партньорския
     * API (docs/deregistration.md, решение 11). Историческите срещи не се засягат: проверката е по
     * датата на срещата, не по датата на въвеждане. */
    private void requireRegisteredAttendees(List<Attendee> attendees, LocalDate meetingDate) {
        for (Attendee attendee : attendees) {
            if (attendee.fullName() == null || attendee.fullName().isBlank()
                    || attendee.email() == null || attendee.email().isBlank()) {
                throw new DomainException("Имената и е-пощата са задължителни за всеки представител на интереси "
                        + "и друг присъствал.");
            }
            String number = attendee.registrationNumber().map(String::trim).filter(n -> !n.isEmpty()).orElse(null);
            if (number == null) {
                continue;
            }
            RegistryRecord record = findRegistryRecord.findByRegistrationNumber(number)
                    .orElseThrow(() -> new DomainException(
                            "Номер " + number + " не е регистрационен номер на представител на интереси в регистъра."));
            if (!record.wasRegisteredOn(meetingDate)) {
                String reason = record.deregisteredAt()
                        .map(d -> "вписването е заличено на "
                                + java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")
                                        .format(d.atZone(java.time.ZoneId.of("Europe/Sofia"))))
                        .orElse("партидата не е вписана към тази дата");
                throw new DomainException("Номер " + number + " не е на вписан представител на интереси към датата на "
                        + "срещата (" + reason + ").");
            }
        }
    }

    private Instant requireRegisteredAt(RegistryIdentifier meetingId) {
        return registeredAt(meetingId)
                .orElseThrow(() -> new DomainException("Липсва журнален запис за вписване на среща " + meetingId));
    }

    private record MeetingPayload(String meetingNumber, String authorityBodyCode, LocalDate meetingDate,
                                   List<OfficialAttendee> officialAttendees, List<Attendee> attendees, String topic,
                                   DraftActReference draftActReference, Optional<String> desiredImpact,
                                   Optional<String> previousMeetingNumber) {
        MeetingPayload(Meeting m) {
            this(m.meetingNumber().value(), m.authorityBodyCode(), m.meetingDate(), m.officialAttendees(),
                    m.attendees(), m.topic(), m.draftActReference(), m.desiredImpact(),
                    m.previousMeetingNumber().map(MeetingNumber::value));
        }
    }
}
