package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.QualifiedTimestamp;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m06.domain.PublicRegistryEntry;
import bg.bulnao.trbg.m06.port.in.MeetingSearchCriteria;
import bg.bulnao.trbg.m06.domain.PublicRegistryHistoryEntry;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicPortalServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;

    /** A ← B ← C и D продължава A: от всяка среща веригата е цялото дърво, по дата. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {1, 2, 3, 4})
    void meeting_chain_is_the_whole_tree_from_any_of_its_meetings(int asked) {
        FindMeeting findMeeting = mock(FindMeeting.class);
        var a = chained(1, 0);
        var b = chained(2, 1);
        var c = chained(3, 2);
        var d = chained(4, 1);
        for (var m : List.of(a, b, c, d)) {
            when(findMeeting.findByMeetingNumber(m.meetingNumber())).thenReturn(Optional.of(m));
        }
        when(findMeeting.findByPreviousMeetingNumber(a.meetingNumber())).thenReturn(List.of(d, b));
        when(findMeeting.findByPreviousMeetingNumber(b.meetingNumber())).thenReturn(List.of(c));

        var service = new PublicPortalService(mock(FindRegistryRecord.class), findMeeting, mock(FindDraftActs.class),
                mock(ReadJournal.class));

        assertThat(service.meetingChain(number(asked).value()))
                .extracting(bg.bulnao.trbg.m06.domain.PublicMeeting::meetingNumber)
                .containsExactly(a.meetingNumber().value(), b.meetingNumber().value(), c.meetingNumber().value(),
                        d.meetingNumber().value());
    }

    private static bg.bulnao.trbg.m04.domain.MeetingNumber number(int seq) {
        return bg.bulnao.trbg.m04.domain.MeetingNumber.format(2026, seq);
    }

    private static bg.bulnao.trbg.m04.domain.Meeting chained(int seq, int previous) {
        return bg.bulnao.trbg.m04.domain.Meeting.restore(RegistryIdentifier.generate(), "X", number(seq),
                previous == 0 ? Optional.empty() : Optional.of(number(previous)), LocalDate.of(2026, 11, seq),
                List.of(new bg.bulnao.trbg.m04.domain.OfficialAttendee("Иван", "директор")),
                List.of(new bg.bulnao.trbg.m04.domain.Attendee("Мария", "m@example.bg", Optional.empty(), Optional.empty())),
                "тема", new bg.bulnao.trbg.m04.domain.DraftActReference(Optional.of("54-354-01-1"), Optional.empty()),
                Optional.empty());
    }

    @Test
    void the_full_list_carries_previous_registrations_too() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        RegistryRecord old = naturalPersonRecord("1234567890", "Иван Иванов", RegistrationStatus.DEREGISTERED);
        RegistryRecord current = naturalPersonRecord("1234567890", "Иван Иванов", RegistrationStatus.REGISTERED);
        old = old.withLifecycle(Instant.now().minus(300, ChronoUnit.DAYS), Instant.now().minus(200, ChronoUnit.DAYS), "x");
        current = current.withLifecycle(Instant.now().minus(10, ChronoUnit.DAYS), null, null);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(current));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of(old));
        var service = new PublicPortalService(findRegistryRecord, mock(FindMeeting.class), mock(FindDraftActs.class),
                mock(ReadJournal.class));

        String number = current.registrationNumber().orElseThrow().value();
        assertThat(service.findAll()).filteredOn(e -> e.status() == RegistrationStatus.REGISTERED)
                .singleElement().satisfies(e -> {
                    assertThat(e.registrationNumber()).isEqualTo(number);
                    assertThat(e.previousRegistrationNumbers()).hasSize(1);
                });
    }

    @Test
    void search_never_exposes_national_id_or_contact_data() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord record = naturalPersonRecord("1234567890", "Иван Иванов", RegistrationStatus.REGISTERED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(record));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        PublicPortalService service = new PublicPortalService(findRegistryRecord, findMeeting, findDraftActs, readJournal);

        Optional<PublicRegistryEntry> found = service.findByNationalId("1234567890");

        assertThat(found).isPresent();
        assertThat(found.get().name()).isEqualTo("Иван Иванов");
        // PublicRegistryEntry has no nationalId/email/mobilePhone fields at all — type-level guarantee (чл. 20 ЗППИ).
        assertThat(PublicRegistryEntry.class.getRecordComponents())
                .extracting(c -> c.getName().toLowerCase())
                .noneMatch(n -> n.contains("national") || n.contains("email") || n.contains("phone"));
    }

    @Test
    void advanced_search_combines_criteria_with_AND_and_matches_draft_act_names() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord ivan = naturalPersonRecord("1111111111", "Иван Иванов", RegistrationStatus.REGISTERED);
        RegistryRecord petar = naturalPersonRecord("2222222222", "Петър Петров", RegistrationStatus.REGISTERED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(ivan, petar));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        PublicPortalService service = new PublicPortalService(findRegistryRecord, findMeeting, findDraftActs, readJournal);

        // "н/п" е actDescription-ът на декларирания проект на акт в naturalPersonRecord — свободният текст го хваща
        var byDraftActAndArea = service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                "н/п", bg.bulnao.trbg.m01.domain.EntryType.NATURAL_PERSON, null, "09", null, null, null, null));
        assertThat(byDraftActAndArea).hasSize(2);

        // добавяме несъвпадаща сфера → И-условието изключва всичко
        var noMatch = service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                "н/п", null, null, "99", null, null, null, null));
        assertThat(noMatch).isEmpty();

        // празни критерии → празен резултат (не изсипва целия регистър)
        assertThat(service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                null, null, null, null, null, null, null, null))).isEmpty();

        // точно съвпадение по ЕГН/ЛНЧ, комбинирано със свободен текст
        var byNationalId = service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                "Иван", null, null, null, null, "1111111111", null, null));
        assertThat(byNationalId).singleElement()
                .extracting(bg.bulnao.trbg.m06.domain.PublicRegistryEntry::name).isEqualTo("Иван Иванов");
    }

    @Test
    void repeated_reads_within_the_ttl_hit_the_repository_only_once() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord ivan = naturalPersonRecord("1111111111", "Иван Иванов", RegistrationStatus.REGISTERED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(ivan));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        PublicPortalService service = new PublicPortalService(findRegistryRecord, findMeeting, findDraftActs, readJournal);

        service.searchByName("Иван");
        service.findByNationalId("1111111111");
        service.findAll();

        verify(findRegistryRecord, times(1)).findByStatus(RegistrationStatus.REGISTERED);
        verify(findRegistryRecord, times(1)).findByStatus(RegistrationStatus.DEREGISTERED);
    }

    @Test
    void search_excludes_records_not_yet_registered() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of());
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        PublicPortalService service = new PublicPortalService(findRegistryRecord, findMeeting, findDraftActs, readJournal);

        assertThat(service.searchByName("Иванов")).isEmpty();
    }

    @Test
    void history_is_sorted_chronologically_without_payload_and_internal_steps() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        ReadJournal readJournal = mock(ReadJournal.class);

        RegistryRecord record = naturalPersonRecord("1234567890", "Иван Иванов", RegistrationStatus.REGISTERED);
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(record));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());

        Instant t1 = Instant.now().minus(2, ChronoUnit.DAYS);
        Instant t2 = Instant.now().minus(1, ChronoUnit.DAYS);
        when(readJournal.readChain(record.id())).thenReturn(List.of(
                journalEntry(record.id(), "RegistryRecordRegistered", t2),
                journalEntry(record.id(), "DeclarationSealed", t1),
                journalEntry(record.id(), "CorrectionsRequested", t1),
                journalEntry(record.id(), "RegistryRecordSubmitted", t1)));

        PublicPortalService service = new PublicPortalService(findRegistryRecord, findMeeting, findDraftActs, readJournal);

        List<PublicRegistryHistoryEntry> history = service.history(
                record.registrationNumber().map(RegistrationNumber::value).orElseThrow());

        assertThat(history).extracting(PublicRegistryHistoryEntry::eventType)
                .containsExactly("RegistryRecordSubmitted", "RegistryRecordRegistered");
    }

    /** За чужденец без ЕГН/ЛНЧ „идентификаторът“ е датата на раждане — публичното търсене не я потвърждава. */
    @Test
    void date_of_birth_is_not_searchable_as_a_national_id() {
        FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
        RegistryRecord foreigner = naturalPersonRecord("OTHER", "1975-08-02", "John Smith", RegistrationStatus.REGISTERED,
                new NaturalPersonPrincipal(new Person("OTHER", "1980-01-15", "Anna", Optional.empty(), "Lee")));
        when(findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED)).thenReturn(List.of(foreigner));
        when(findRegistryRecord.findByStatus(RegistrationStatus.DEREGISTERED)).thenReturn(List.of());
        PublicPortalService service = new PublicPortalService(findRegistryRecord, mock(FindMeeting.class),
                mock(FindDraftActs.class), mock(ReadJournal.class));

        assertThat(service.findByNationalId("1975-08-02")).isEmpty();
        assertThat(service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                null, null, null, null, null, "1975-08-02", null, null))).isEmpty();
        assertThat(service.search(new bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria(
                "1980-01-15", null, null, null, null, null, null, null))).isEmpty();
        // по име се намира както преди
        assertThat(service.searchByName("Smith")).hasSize(1);
    }

    private static RegistryRecord naturalPersonRecord(String nationalId, String fullName, RegistrationStatus status) {
        return naturalPersonRecord("EGN", nationalId, fullName, status, null);
    }

    private static RegistryRecord naturalPersonRecord(String identifierType, String nationalId, String fullName,
                                                      RegistrationStatus status, Principal principal) {
        String[] nameParts = fullName.split(" ", 2);
        Person person = new Person(identifierType, nationalId, nameParts[0], Optional.empty(),
                nameParts.length > 1 ? nameParts[1] : nameParts[0]);
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        List<String> policyAreas = List.of("09");
        List<String> areaOfInterest = List.of("1400");
        List<DraftActReference> draftActs =
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, principal, policyAreas, areaOfInterest, draftActs,
                status, RegistrationNumber.generate(2026, "0500", 1, 1), null, null, null);
    }

    @Test
    void searchMeetings_filters_sorts_newest_first_and_pages_loading_details_only_for_the_page() {
        FindMeeting findMeeting = mock(FindMeeting.class);
        FindDraftActs findDraftActs = mock(FindDraftActs.class);
        LocalDate d = LocalDate.of(2026, 3, 1);
        List<bg.bulnao.trbg.m04.domain.Meeting> meetings = new java.util.ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            meetings.add(meeting(i, d.plusDays(i), i % 2 == 0 ? "Закон за горите" : "Бюджет", "Иван Иванов", "RN-" + i));
        }
        meetings.add(meeting(26, d.minusYears(1), "Закон за водите", "Петър Петров", "RN-X"));
        when(findMeeting.findByAuthorityBodyCode("1000")).thenReturn(meetings);
        when(findDraftActs.linkedMeetingNumbers()).thenReturn(java.util.Set.of(
                bg.bulnao.trbg.m04.domain.MeetingNumber.format(2026, 2).value()));
        PublicPortalService service = new PublicPortalService(mock(FindRegistryRecord.class), findMeeting,
                findDraftActs, mock(ReadJournal.class));

        var all = service.searchMeetings(new MeetingSearchCriteria("1000", null, null, null, null, null, null), 1, 20);
        assertThat(all.totalElements()).isEqualTo(26);
        assertThat(all.content()).hasSize(6);
        assertThat(all.content().get(all.content().size() - 1).meetingDate()).isEqualTo(d.minusYears(1));
        verify(findDraftActs, times(6)).findByLinkedMeetingNumber(org.mockito.ArgumentMatchers.any());

        var filtered = service.searchMeetings(new MeetingSearchCriteria("1000", d.plusDays(2), d.plusDays(10),
                " закон ", null, null, "dateAsc"), 0, 20);
        assertThat(filtered.content()).extracting(m -> m.meetingDate().getDayOfMonth())
                .containsExactly(3, 5, 7, 9, 11);

        assertThat(service.searchMeetings(new MeetingSearchCriteria("1000", null, null, null, "rn-x", null, null), 0, 20)
                .content()).extracting(m -> m.topic()).containsExactly("Закон за водите");
        assertThat(service.searchMeetings(new MeetingSearchCriteria("1000", null, null, null, "петров", null, null), 0, 20)
                .totalElements()).isEqualTo(1);
        assertThat(service.searchMeetings(new MeetingSearchCriteria("1000", null, null, null, null, true, null), 0, 20)
                .content()).extracting(m -> m.meetingNumber())
                .containsExactly(bg.bulnao.trbg.m04.domain.MeetingNumber.format(2026, 2).value());
        assertThat(service.searchMeetings(new MeetingSearchCriteria("1000", null, null, null, null, false, null), 0, 20)
                .totalElements()).isEqualTo(25);
    }

    private static bg.bulnao.trbg.m04.domain.Meeting meeting(int seq, LocalDate date, String topic, String attendee,
                                                             String registrationNumber) {
        return bg.bulnao.trbg.m04.domain.Meeting.restore(RegistryIdentifier.generate(), "1000",
                bg.bulnao.trbg.m04.domain.MeetingNumber.format(2026, seq), Optional.empty(), date,
                List.of(new bg.bulnao.trbg.m04.domain.OfficialAttendee("Министър", "министър")),
                List.of(new bg.bulnao.trbg.m04.domain.Attendee(attendee, "a@example.bg", Optional.empty(),
                        Optional.of(registrationNumber))),
                topic, new bg.bulnao.trbg.m04.domain.DraftActReference(Optional.empty(), Optional.empty()),
                Optional.empty());
    }

    private static JournalRecord journalEntry(RegistryIdentifier aggregateId, String eventType, Instant occurredAt) {
        return JournalRecord.restore(UUID.randomUUID(), aggregateId, eventType, "{}", ACTOR, occurredAt,
                QualifiedTimestamp.mock(occurredAt), null, "hash");
    }
}
