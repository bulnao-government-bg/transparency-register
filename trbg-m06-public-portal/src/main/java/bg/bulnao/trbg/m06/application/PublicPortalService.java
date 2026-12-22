package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.m01.domain.IdentityKey;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftActFootprint;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m06.domain.*;
import bg.bulnao.trbg.m06.port.in.MeetingSearchCriteria;
import bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria;
import bg.bulnao.trbg.m06.port.in.SearchPublicRegistry;
import bg.bulnao.trbg.m06.port.in.ViewLegislativeFootprint;
import bg.bulnao.trbg.m06.port.in.ViewPublicCalendar;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Изгражда публичните проекции при поискване, върху портовете за справки на
 * М01/М04/М05/М12 — не поддържа собствено копие на данните (раздел 4.6:
 * "уеб интерфейс върху публичните проекции"). Всяко преобразуване към публичен
 * DTO е там, където се прилага контролът по чл. 20 ЗППИ — веднъж на едно място.
 */
@Service
public class PublicPortalService implements SearchPublicRegistry, ViewPublicCalendar, ViewLegislativeFootprint {

    /** Само тези статуси са публично видими — заявяванията в процес не са "вписване" по чл. 7, ал. 4. */
    private static final Set<RegistrationStatus> PUBLIC_STATUSES =
            EnumSet.of(RegistrationStatus.REGISTERED, RegistrationStatus.DEREGISTERED);

    /** Всяко публично четене (търсене, отделни справки, отворени данни) минаваше през
     * пълно зареждане + jsonb десериализация на всички публично видими партиди. Кратък
     * снапшот (данните се менят рядко — вписване/заличаване) маха този разход при
     * повтарящи се заявки и премахва DDoS усилвателя.
     * ponytail: 60 сек staleness таван; при реален ръст на обема — индексирано търсене
     * (pg_trgm/tsvector върху particulars_json + JpaSpecificationExecutor), не по-дълъг кеш. */
    private static final Duration SNAPSHOT_TTL = Duration.ofSeconds(60);
    private static final int RETENTION_YEARS = 5;
    /** Публичната история — само правно значимите събития; вътрешните стъпки (печат, проверка,
     * указания, справки, заявления за заличаване) не се показват. */
    private static final Set<String> PUBLIC_HISTORY_EVENTS = Set.of("RegistryRecordSubmitted",
            "RegistryRecordRegistered", "ParticularsChanged", "DraftActsAdded", "RegistryRecordDeregistered");

    private final FindRegistryRecord findRegistryRecord;
    private final FindMeeting findMeeting;
    private final FindDraftActs findDraftActs;
    private final ReadJournal readJournal;

    private volatile PublicRecordsSnapshot snapshot;

    private record PublicRecordsSnapshot(List<RegistryRecord> records, Instant builtAt) {
    }

    public PublicPortalService(FindRegistryRecord findRegistryRecord, FindMeeting findMeeting,
                                FindDraftActs findDraftActs, ReadJournal readJournal) {
        this.findRegistryRecord = findRegistryRecord;
        this.findMeeting = findMeeting;
        this.findDraftActs = findDraftActs;
        this.readJournal = readJournal;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicRegistryEntry> findByRegistrationNumber(String registrationNumber) {
        return publicRecords().stream()
                .filter(r -> r.registrationNumber().map(RegistrationNumber::value).map(v -> v.equals(registrationNumber)).orElse(false))
                .findFirst()
                .map(r -> withPreviousRegistrations(toPublicEntry(r), r, publicRecords()));
    }

    /** „Предишно вписване" — заличени партиди на същата двойка (декларатор, възложител), които още са
     * публично видими (docs/deregistration.md, решение 15). */
    private static PublicRegistryEntry withPreviousRegistrations(PublicRegistryEntry e, RegistryRecord r,
                                                                 List<RegistryRecord> candidates) {
        IdentityKey declarant = IdentityKey.of(r.particulars());
        Optional<IdentityKey> principal = r.principal().map(IdentityKey::of);
        List<String> previous = candidates.stream()
                .filter(o -> !o.id().equals(r.id()) && o.status() == RegistrationStatus.DEREGISTERED)
                .filter(o -> IdentityKey.of(o.particulars()).equals(declarant)
                        && o.principal().map(IdentityKey::of).equals(principal))
                .filter(o -> o.deregisteredAt().isPresent() && r.registeredAt().map(o.deregisteredAt().get()::isBefore).orElse(true))
                .sorted(Comparator.comparing(o -> o.deregisteredAt().get()))
                .map(o -> o.registrationNumber().map(RegistrationNumber::value).orElse(""))
                .toList();
        return new PublicRegistryEntry(e.registrationNumber(), e.entryType(), e.status(), e.name(), e.representatives(),
                e.registrationCode(), e.policyAreaCodes(), e.areaOfInterestCodes(), e.compensated(), e.principalName(),
                e.principalRegistrationCode(), e.principalCountry(), e.declaredDraftActs(), e.registeredAt(),
                e.deregisteredAt(), previous);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicRegistryEntry> findByNationalId(String nationalId) {
        return publicRecords().stream()
                .filter(r -> r.particulars() instanceof NaturalPersonParticulars np
                        && hasNationalId(np.person(), nationalId))
                .findFirst()
                .map(PublicPortalService::toPublicEntry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> findByRegistrationCode(String registrationCode) {
        return publicRecords().stream()
                .filter(r -> r.particulars() instanceof LegalEntityParticulars lp
                        && lp.identity().identifier().equals(registrationCode))
                .map(PublicPortalService::toPublicEntry)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> searchByName(String query) {
        String needle = query.toLowerCase();
        return publicRecords().stream()
                .filter(r -> name(r.particulars()).toLowerCase().contains(needle))
                .map(PublicPortalService::toPublicEntry)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> findByPolicyAreaCode(String code) {
        return publicRecords().stream()
                .filter(r -> r.policyAreas().contains(code))
                .map(PublicPortalService::toPublicEntry)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> findByAreaOfInterestCode(String code) {
        return publicRecords().stream()
                .filter(r -> r.areaOfInterest().contains(code))
                .map(PublicPortalService::toPublicEntry)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> findAll() {
        List<RegistryRecord> records = publicRecords();
        // по декларатор — за да не се обхожда целият регистър за всяка партида
        Map<IdentityKey, List<RegistryRecord>> byDeclarant = records.stream()
                .collect(Collectors.groupingBy(r -> IdentityKey.of(r.particulars())));
        return records.stream()
                .map(r -> withPreviousRegistrations(toPublicEntry(r), r, byDeclarant.get(IdentityKey.of(r.particulars()))))
                .toList();
    }

    // ponytail: линеен скан над кеширан 60-сек снапшот на всички публично видими партиди
    // (виж publicRecords()). ОК за национален лобистки регистър (стотици до няколко хиляди
    // партиди) — скан над списък в паметта е микросекунди; скъпото беше зареждането +
    // jsonb десериализацията, което снапшотът маха.
    // TODO: при реален ръст на обема — индексирано търсене (pg_trgm/tsvector върху
    // particulars_json + JpaSpecificationExecutor по модела на M12 JournalRecordSpecifications),
    // не по-дълъг кеш и не разширяване на този скан.
    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryEntry> search(RegistrySearchCriteria c) {
        if (c.isEmpty()) {
            return List.of();
        }
        String text = c.text() == null ? null : c.text().toLowerCase();
        return publicRecords().stream()
                .filter(r -> c.entryType() == null || r.entryType() == c.entryType())
                // По подразбиране — само вписаните; заличените се търсят изрично (docs/deregistration.md).
                .filter(r -> r.status() == (c.status() == null ? RegistrationStatus.REGISTERED : c.status()))
                .filter(r -> blank(c.registrationNumber())
                        || r.registrationNumber().map(RegistrationNumber::value)
                                .map(v -> v.equals(c.registrationNumber().trim())).orElse(false))
                .filter(r -> blank(c.registrationCode())
                        || (r.particulars() instanceof LegalEntityParticulars lp
                                && lp.identity().identifier().equals(c.registrationCode().trim())))
                .filter(r -> blank(c.nationalId())
                        || (r.particulars() instanceof NaturalPersonParticulars np
                                && hasNationalId(np.person(), c.nationalId().trim())))
                .filter(r -> blank(c.policyAreaCode()) || r.policyAreas().contains(c.policyAreaCode()))
                .filter(r -> blank(c.areaOfInterestCode()) || r.areaOfInterest().contains(c.areaOfInterestCode()))
                .filter(r -> text == null || text.isBlank() || matchesText(r, text))
                .map(PublicPortalService::toPublicEntry)
                .toList();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Свободен текст: име/наименование, имена на представители, възложител (име/ЕИК/ЕГН-ЛНЧ
     * точно съвпадение — чл. 20 ЗППИ, не се разкрива), наименования на декларирани проекти на актове. */
    private static boolean matchesText(RegistryRecord r, String needle) {
        if (name(r.particulars()).toLowerCase().contains(needle)) {
            return true;
        }
        if (representatives(r.particulars()).stream().anyMatch(n -> n.toLowerCase().contains(needle))) {
            return true;
        }
        String principalName = principalName(r.principal());
        if (principalName != null && principalName.toLowerCase().contains(needle)) {
            return true;
        }
        String principalCode = principalRegistrationCode(r.principal());
        if (principalCode != null && principalCode.equalsIgnoreCase(needle)) {
            return true;
        }
        if (principalNationalIdMatches(r.principal(), needle)) {
            return true;
        }
        return r.draftActs().stream().anyMatch(d ->
                d.actDescription().toLowerCase().contains(needle)
                        || d.actId().map(String::toLowerCase).map(v -> v.contains(needle)).orElse(false));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicRegistryHistoryEntry> history(String registrationNumber) {
        return findByRegistryIdentifier(registrationNumber)
                .map(id -> readJournal.readChain(id).stream()
                        .filter(e -> PUBLIC_HISTORY_EVENTS.contains(e.eventType()))
                        .sorted(Comparator.comparing(JournalRecord::occurredAt))
                        .map(e -> new PublicRegistryHistoryEntry(e.eventType(), e.occurredAt()))
                        .toList())
                .orElse(List.of());
    }

    // ponytail: филтрите са in-memory върху срещите на един орган (стотици — една заявка, без
    // N+1); скъпото (обвързани проекти от М05) е само за страницата. При десетки хиляди — SQL.
    @Override
    @Transactional(readOnly = true)
    public PagedResult<PublicMeeting> searchMeetings(MeetingSearchCriteria c, int page, int size) {
        Set<String> linkedNumbers = c.linked() == null ? Set.of() : findDraftActs.linkedMeetingNumbers();
        String topic = blankToNull(c.topic());
        String rep = blankToNull(c.representative());
        Comparator<Meeting> byDate = Comparator.comparing(Meeting::meetingDate);
        Comparator<Meeting> order = switch (c.sort() == null ? "date" : c.sort()) {
            case "dateAsc" -> byDate;
            case "number" -> Comparator.comparing(m -> m.meetingNumber().value());
            case "topic" -> Comparator.comparing(m -> m.topic() == null ? "" : m.topic().toLowerCase());
            default -> byDate.reversed();
        };
        List<Meeting> filtered = findMeeting.findByAuthorityBodyCode(c.authorityBodyCode()).stream()
                .filter(m -> c.from() == null || !m.meetingDate().isBefore(c.from()))
                .filter(m -> c.to() == null || !m.meetingDate().isAfter(c.to()))
                .filter(m -> topic == null || (m.topic() != null && m.topic().toLowerCase().contains(topic)))
                .filter(m -> rep == null || m.attendees().stream().anyMatch(a ->
                        a.fullName().toLowerCase().contains(rep)
                                || a.legalEntityName().map(n -> n.toLowerCase().contains(rep)).orElse(false)
                                || a.registrationNumber().map(n -> n.equalsIgnoreCase(rep)).orElse(false)))
                .filter(m -> c.linked() == null || c.linked() == (linkedNumbers.contains(m.meetingNumber().value())
                        || m.draftActReference().nationalAssemblySignature().isPresent()
                        || m.draftActReference().pokConsultationNumber().isPresent()))
                .sorted(order)
                .toList();
        PagedResult<Meeting> slice = PagedResult.of(filtered, page, size);
        return new PagedResult<>(slice.content().stream().map(this::toPublicMeeting).toList(),
                slice.totalElements(), slice.page(), slice.size());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim().toLowerCase();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicMeeting> meetingByNumber(String meetingNumber) {
        return findMeeting.findByMeetingNumber(MeetingNumber.of(meetingNumber)).map(this::toPublicMeeting);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicMeeting> meetingChain(String meetingNumber) {
        Optional<Meeting> startOpt = findMeeting.findByMeetingNumber(MeetingNumber.of(meetingNumber));
        if (startOpt.isEmpty()) {
            return List.of();
        }

        // Walk backward to the earliest meeting in the chain (cycle-guarded — the
        // chain is built from user-supplied "previous meeting number" references).
        Meeting earliest = startOpt.get();
        Set<MeetingNumber> visited = new HashSet<>();
        visited.add(earliest.meetingNumber());
        while (earliest.previousMeetingNumber().isPresent()) {
            MeetingNumber previousNumber = earliest.previousMeetingNumber().get();
            if (!visited.add(previousNumber)) {
                break;
            }
            Optional<Meeting> previous = findMeeting.findByMeetingNumber(previousNumber);
            if (previous.isEmpty()) {
                break;
            }
            earliest = previous.get();
        }

        // Walk forward from the earliest meeting; a meeting may have several follow-ups, so collect
        // all branches (own cycle guard — the backward walk has already visited the start's ancestors).
        List<Meeting> chain = new ArrayList<>(List.of(earliest));
        Set<MeetingNumber> collected = new HashSet<>(Set.of(earliest.meetingNumber()));
        for (int i = 0; i < chain.size(); i++) {
            for (Meeting next : findMeeting.findByPreviousMeetingNumber(chain.get(i).meetingNumber())) {
                if (collected.add(next.meetingNumber())) {
                    chain.add(next);
                }
            }
        }
        return chain.stream()
                .sorted(Comparator.comparing(Meeting::meetingDate).thenComparing(m -> m.meetingNumber().value()))
                .map(this::toPublicMeeting).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicMeeting> meetingsForRegistrationNumber(String registrationNumber) {
        return findMeeting.findAll().stream()
                .filter(m -> m.attendees().stream()
                        .anyMatch(a -> a.registrationNumber().map(registrationNumber::equals).orElse(false)))
                .map(this::toPublicMeeting)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicMeeting> allMeetings() {
        return findMeeting.findAll().stream().map(this::toPublicMeeting).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicDraftActFootprint> footprint(String draftActId) {
        DraftActFootprint footprint = findDraftActs.footprint(RegistryIdentifier.of(draftActId)).orElse(null);
        if (footprint == null) {
            return Optional.empty();
        }
        var draftAct = footprint.draftAct();
        return Optional.of(new PublicDraftActFootprint(draftAct.id().toString(), draftAct.actType(),
                draftAct.identifier(), draftAct.publicationUrl(),
                footprint.meetings().stream().map(this::toPublicMeeting).toList()));
    }

    private List<RegistryRecord> publicRecords() {
        PublicRecordsSnapshot current = snapshot;
        if (current != null && Duration.between(current.builtAt(), Instant.now()).compareTo(SNAPSHOT_TTL) < 0) {
            return current.records();
        }
        // Benign гонка — два едновременни презарежда просто правят двойна работа веднъж;
        // не заслужава lock (findByStatus връща обикновени domain обекти, не JPA-managed).
        List<RegistryRecord> fresh = PUBLIC_STATUSES.stream()
                .flatMap(s -> findRegistryRecord.findByStatus(s).stream())
                .filter(PublicPortalService::withinRetention).toList();
        snapshot = new PublicRecordsSnapshot(fresh, Instant.now());
        return fresh;
    }

    private Optional<RegistryIdentifier> findByRegistryIdentifier(String registrationNumber) {
        return publicRecords().stream()
                .filter(r -> r.registrationNumber().map(RegistrationNumber::value).map(v -> v.equals(registrationNumber)).orElse(false))
                .map(RegistryRecord::id)
                .findFirst();
    }

    /** Чл. 16, ал. 2 ЗППИ: заличената партида се показва 5 години от заличаването, после се скрива
     * (само скриване — решение 14 в docs/deregistration.md; филтър при четене, без планирана задача). */
    static boolean withinRetention(RegistryRecord r) {
        return r.status() != RegistrationStatus.DEREGISTERED || r.deregisteredAt()
                .map(d -> d.atZone(ZoneId.of("Europe/Sofia")).plusYears(RETENTION_YEARS).toInstant().isAfter(Instant.now()))
                .orElse(true);
    }

    static PublicRegistryEntry toPublicEntry(RegistryRecord r) {
        Particulars p = r.particulars();
        return new PublicRegistryEntry(
                r.registrationNumber().map(RegistrationNumber::value).orElse(null),
                r.entryType(), r.status(), name(p), representatives(p),
                registrationCode(p), r.policyAreas(), r.areaOfInterest(), r.principal().isPresent(),
                principalName(r.principal()), principalRegistrationCode(r.principal()), principalCountry(r.principal()),
                r.draftActs().stream()
                        .map(d -> new PublicDraftAct(d.actType(), d.actId().orElse(null),
                                d.actLink().orElse(null), d.actDescription(), d.declaredAt().orElse(null)))
                        .toList(),
                r.registeredAt().orElse(null), r.deregisteredAt().orElse(null), List.of());
    }

    private static String principalName(Optional<Principal> principal) {
        return principal.map(pr -> switch (pr) {
            case NaturalPersonPrincipal np -> np.person().fullName();
            case LegalEntityPrincipal lp -> lp.identity().companyName();
        }).orElse(null);
    }

    private static String principalRegistrationCode(Optional<Principal> principal) {
        return principal.filter(pr -> pr instanceof LegalEntityPrincipal)
                .map(pr -> ((LegalEntityPrincipal) pr).identity().identifier())
                .orElse(null);
    }

    private static String principalCountry(Optional<Principal> principal) {
        return principal.filter(pr -> pr instanceof LegalEntityPrincipal)
                .map(pr -> ((LegalEntityPrincipal) pr).identity().registrationCountry())
                .orElse(null);
    }

    private static boolean principalNationalIdMatches(Optional<Principal> principal, String exact) {
        return principal.filter(pr -> pr instanceof NaturalPersonPrincipal)
                .map(pr -> hasNationalId(((NaturalPersonPrincipal) pr).person(), exact))
                .orElse(false);
    }

    /** Само ЕГН/ЛНЧ. При друг вид „идентификаторът“ е дата на раждане — потвърждаването му би позволило
     * датите да се изброят през публичното търсене (чл. 20 ЗППИ). */
    private static boolean hasNationalId(Person person, String value) {
        return person.hasVerifiableIdentifier() && person.identifier().equals(value);
    }

    private static String name(Particulars p) {
        return switch (p) {
            case NaturalPersonParticulars np -> np.person().fullName();
            case LegalEntityParticulars lp -> lp.identity().companyName();
            default -> throw new IllegalStateException("Непознат вид обстоятелства: " + p);
        };
    }

    private static List<String> representatives(Particulars p) {
        return p instanceof LegalEntityParticulars lp
                ? lp.representatives().stream().map(Person::fullName).toList()
                : List.of();
    }

    private static String registrationCode(Particulars p) {
        return p instanceof LegalEntityParticulars lp ? lp.identity().identifier() : null;
    }

    // ponytail: N+1 — по 1 заявка за обвързани проекти на акт + по 1 за linkedAt на всеки,
    // за всяка среща в списъка. ОК за календар на един орган (десетки срещи); при ръст
    // batch зареждане по номера на срещите.
    PublicMeeting toPublicMeeting(Meeting m) {
        List<PublicAttendee> attendees = m.attendees().stream()
                .map(a -> new PublicAttendee(a.fullName(), a.legalEntityName(), a.registrationNumber()))
                .toList();
        MeetingNumber mn = m.meetingNumber();
        List<PublicLinkedDraftAct> linked = findDraftActs.findByLinkedMeetingNumber(mn).stream()
                .map(d -> new PublicLinkedDraftAct(d.actType(), d.identifier().orElse(null), d.title().orElse(null),
                        d.publicationUrl(), findDraftActs.linkedAt(d.id(), mn).orElse(null)))
                .toList();
        return new PublicMeeting(mn.value(), m.previousMeetingNumber().map(MeetingNumber::value),
                m.authorityBodyCode(), m.meetingDate(), m.officialAttendees(), attendees, m.topic(),
                m.draftActReference().nationalAssemblySignature(), m.draftActReference().pokConsultationNumber(),
                m.desiredImpact(), linked);
    }
}
