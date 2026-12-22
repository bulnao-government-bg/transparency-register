package bg.bulnao.trbg.m05.application;

import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.application.MeetingNotifier;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.domain.DraftActFootprint;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m05.port.in.LinkMeetingToDraftAct;
import bg.bulnao.trbg.m05.port.in.RegisterDraftAct;
import bg.bulnao.trbg.m05.port.in.UnlinkMeetingFromDraftAct;
import bg.bulnao.trbg.m05.port.out.DraftActRepository;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Оркестрира проектите на актове и връзката им със срещите от М04 (чл. 11 от
 * Наредбата). {@link #link} проверява през {@link FindMeeting}, че срещата
 * съществува, преди да я добави към отпечатъка — М05 не притежава срещите,
 * само реферира номерата им.
 *
 * <p>Разкачването е позволено до 3 дни от СВЪРЗВАНЕТО (не от регистрацията на самия акт) —
 * огледално на 3-дневния прозорец за корекция на среща в М04 ({@code MeetingService}); след
 * прозореца изисква {@code ADMINISTRATOR} (override, не твърд hard block). {@code linkedAt} се
 * пази директно в draft_act_meeting_link (виж V29) — за разлика от {@code registeredAt} по-долу
 * (все още извеждан от журнала, М12), тъй като линкването е many-to-many връзка по двойка
 * проект+среща, не еднократно събитие на самия агрегат.
 */
@Service
public class DraftActService implements RegisterDraftAct, LinkMeetingToDraftAct, UnlinkMeetingFromDraftAct, FindDraftActs {

    private static final String EVENT_TYPE_REGISTERED = "DraftActRegistered";
    static final int UNLINK_WINDOW_DAYS = 3;

    private final DraftActRepository repository;
    private final FindMeeting findMeeting;
    private final AppendJournalEntry journal;
    private final ReadJournal readJournal;
    private final MeetingNotifier meetingNotifier;

    public DraftActService(DraftActRepository repository, FindMeeting findMeeting, AppendJournalEntry journal,
                            ReadJournal readJournal, MeetingNotifier meetingNotifier) {
        this.repository = repository;
        this.findMeeting = findMeeting;
        this.journal = journal;
        this.readJournal = readJournal;
        this.meetingNotifier = meetingNotifier;
    }

    @Override
    @Transactional
    public RegistryIdentifier register(String actType, Optional<String> identifier, Optional<String> title,
                                        String publicationUrl, String registeredByAuthorityBodyCode, Actor actor) {
        DraftAct.Submission submission = DraftAct.register(actType, identifier, title, publicationUrl,
                registeredByAuthorityBodyCode, actor);
        repository.save(submission.draftAct());
        journal.append(submission.event(), PayloadJson.serialize(new DraftActPayload(submission.draftAct())));
        return submission.draftAct().id();
    }

    @Override
    @Transactional
    public void link(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Actor actor) {
        DraftAct draftAct = repository.findById(draftActId)
                .orElseThrow(() -> new DomainException("Няма проект на акт с идентификатор " + draftActId));
        Meeting meeting = findMeeting.findByMeetingNumber(meetingNumber)
                .orElseThrow(() -> new DomainException("Няма среща с номер " + meetingNumber + " в М04"));

        Instant linkedAt = Instant.now();
        draftAct.linkMeeting(meetingNumber, actor).ifPresent(event -> {
            repository.linkMeeting(draftActId, meetingNumber, linkedAt);
            journal.append(event, PayloadJson.serialize(new DraftActPayload(draftAct)));
            meetingNotifier.draftActLinkChanged(meeting, true, draftActId, displayTitle(draftAct),
                    draftAct.publicationUrl(), actor);
        });
    }

    @Override
    @Transactional
    public void unlink(RegistryIdentifier draftActId, MeetingNumber meetingNumber, Actor actor) {
        DraftAct draftAct = repository.findById(draftActId)
                .orElseThrow(() -> new DomainException("Няма проект на акт с идентификатор " + draftActId));

        Optional<Instant> linkedAt = repository.findLinkedAt(draftActId, meetingNumber);
        boolean isAdmin = actor instanceof Actor.Person p && p.role() == Actor.Role.ADMINISTRATOR;
        if (linkedAt.isPresent() && Instant.now().isAfter(LegalDeadline.endOf(linkedAt.get(), UNLINK_WINDOW_DAYS)) && !isAdmin) {
            throw new DomainException(
                    "Изтекъл е 3-дневният срок за разкачане на среща %s от проект на акт — необходим е администраторски достъп."
                            .formatted(meetingNumber));
        }

        draftAct.unlinkMeeting(meetingNumber, actor).ifPresent(event -> {
            repository.unlinkMeeting(draftActId, meetingNumber);
            journal.append(event, PayloadJson.serialize(new DraftActPayload(draftAct)));
            // Оттеглена (изтрита) среща няма присъствали за уведомяване.
            findMeeting.findByMeetingNumber(meetingNumber).ifPresent(meeting -> meetingNotifier.draftActLinkChanged(
                    meeting, false, draftActId, displayTitle(draftAct), draftAct.publicationUrl(), actor));
        });
    }

    /** Наименование → идентификатор → код на вида акт (номенклатура ACTTYPE). */
    private static String displayTitle(DraftAct act) {
        return act.title().filter(t -> !t.isBlank())
                .or(() -> act.identifier().filter(i -> !i.isBlank()))
                .orElse(act.actType());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DraftAct> findById(RegistryIdentifier id) {
        return repository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DraftAct> findByLinkedMeetingNumber(MeetingNumber meetingNumber) {
        return repository.findByLinkedMeetingNumber(meetingNumber);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Set<String> linkedMeetingNumbers() {
        return repository.linkedMeetingNumbers();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> linkedAt(RegistryIdentifier draftActId, MeetingNumber meetingNumber) {
        return repository.findLinkedAt(draftActId, meetingNumber);
    }

    @Override
    @Transactional(readOnly = true)
    public List<bg.bulnao.trbg.m05.domain.MeetingLink> linkedMeetings(RegistryIdentifier draftActId) {
        return repository.findLinkedMeetings(draftActId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DraftActFootprint> footprint(RegistryIdentifier draftActId) {
        return repository.findById(draftActId).map(draftAct -> {
            List<Meeting> meetings = draftAct.linkedMeetingNumbers().stream()
                    .map(findMeeting::findByMeetingNumber)
                    .flatMap(Optional::stream)
                    .toList();
            return new DraftActFootprint(draftAct, meetings);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<DraftAct> findAll() {
        return repository.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DraftAct> findByAuthorityBodyCode(String authorityBodyCode) {
        return repository.findByAuthorityBodyCode(authorityBodyCode);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> registeredAt(RegistryIdentifier id) {
        return readJournal.readChain(id).stream()
                .filter(entry -> entry.eventType().equals(EVENT_TYPE_REGISTERED))
                .map(JournalRecord::occurredAt)
                .max(Comparator.naturalOrder());
    }

    private record DraftActPayload(String actType, String identifier, String title, String publicationUrl,
                                    String registeredByAuthorityBodyCode, List<String> linkedMeetingNumbers) {
        DraftActPayload(DraftAct d) {
            this(d.actType(), d.identifier().orElse(null), d.title().orElse(null), d.publicationUrl(),
                    d.registeredByAuthorityBodyCode().orElse(null),
                    d.linkedMeetingNumbers().stream().map(MeetingNumber::value).toList());
        }
    }
}
