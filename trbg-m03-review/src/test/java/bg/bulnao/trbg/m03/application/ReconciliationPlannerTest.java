package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.RepresentativeChange;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.in.CheckRegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.in.CheckRegistrySubjectStatus.LegalEntityStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ReconciliationPlannerTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;
    private static final UUID RUN = UUID.randomUUID();

    private CheckRegistrySubjectStatus checkRegistrySubjectStatus;
    private ReconciliationPlanner planner;

    private void setUp() {
        checkRegistrySubjectStatus = mock(CheckRegistrySubjectStatus.class);
        planner = new ReconciliationPlanner(checkRegistrySubjectStatus, 0L);
    }

    private static LegalEntityStatus foundStatus(RegistrySubjectStatus status, Manager... representatives) {
        return new LegalEntityStatus(status, true, List.of(representatives));
    }

    private void allRepresentativesActive(RegistryRecord record) {
        when(checkRegistrySubjectStatus.checkNaturalPerson(eq(record.id()), any(), any(), eq(ACTOR)))
                .thenReturn(RegistrySubjectStatus.ACTIVE);
    }

    private static List<String> proposedIds(ReconciliationItem item) {
        return item.proposedRegixRepresentatives().orElseThrow().stream().map(Person::identifier).toList();
    }

    @Test
    void deregisters_natural_person_reported_deceased() {
        setUp();
        RegistryRecord record = naturalPersonRecord("1234567890");
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.DECEASED);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.deregistrationReason()).hasValueSatisfying(r -> assertThat(r).contains("смърт"));
        assertThat(item.runId()).isEqualTo(RUN);
        assertThat(item.recordId()).isEqualTo(record.id());
        assertThat(item.subjectName()).isEqualTo("Иван Иванов");
        assertThat(item.recordModifiedAt()).isEqualTo(record.lastModifiedAt());
        assertThat(item.decision()).isEqualTo(ReconciliationItem.Decision.PENDING);
    }

    @Test
    void no_item_when_subject_is_still_active() {
        setUp();
        RegistryRecord record = naturalPersonRecord("1234567890");
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.ACTIVE);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
    }

    @Test
    void unavailable_registry_is_only_an_information_note() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(new LegalEntityStatus(RegistrySubjectStatus.UNAVAILABLE, false, List.of()));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.actionable()).isFalse();
        assertThat(item.notes()).containsExactly("Регистърът е недостъпен — партидата не е проверена.");
    }

    /** Непроверен възложител или представляващ не бива партидата да изглежда проверена. */
    @ParameterizedTest
    @ValueSource(strings = {"UNAVAILABLE", "NOT_FOUND"})
    void unchecked_principal_leaves_a_note(String status) {
        setUp();
        RegistryRecord record = naturalPersonRecordWithPrincipal("1234567890", "9876543210");
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.ACTIVE);
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "9876543210", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.valueOf(status));

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.actionable()).isFalse();
        assertThat(item.notes()).containsExactly(status.equals("UNAVAILABLE")
                ? "Възложителят не е проверен — регистърът е недостъпен."
                : "Възложителят не е намерен в регистъра.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNAVAILABLE", "NOT_FOUND"})
    void unchecked_representative_leaves_a_note(String status) {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(new LegalEntityStatus(RegistrySubjectStatus.ACTIVE, false, List.of()));
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.valueOf(status));

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        String name = ((LegalEntityParticulars) record.particulars()).representatives().getFirst().fullName();
        assertThat(item.notes()).containsExactly(status.equals("UNAVAILABLE")
                ? "Представляващият " + name + " не е проверен — регистърът е недостъпен."
                : "Представляващият " + name + " не е намерен в регистъра.");
    }

    @Test
    void not_found_subject_is_only_an_information_note() {
        setUp();
        RegistryRecord record = naturalPersonRecord("1234567890");
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.NOT_FOUND);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.actionable()).isFalse();
        assertThat(item.notes()).containsExactly("Субектът не е намерен в регистъра.");
    }

    @Test
    void deregisters_legal_entity_reported_terminated_without_representative_proposal() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.TERMINATED, manager("2222222222")));

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.deregistrationReason()).hasValueSatisfying(r -> assertThat(r).contains("прекратяване"));
        assertThat(item.proposedRegixRepresentatives()).isEmpty();
        assertThat(item.changes()).isEmpty();
        assertThat(item.subjectName()).isEqualTo("ACME EOOD");
    }

    @Test
    void checks_aliveness_of_every_representative_every_cycle_including_regix_confirmed() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890"), manualRep("9999999999")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890")));
        allRepresentativesActive(record);

        planner.plan(RUN, record, ACTOR);

        verify(checkRegistrySubjectStatus).checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR);
        verify(checkRegistrySubjectStatus).checkNaturalPerson(record.id(), "9999999999", "EGN", ACTOR);
    }

    @Test
    void deceased_representative_is_a_note_not_a_deregistration() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890")));
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.DECEASED);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.actionable()).isFalse();
        assertThat(item.notes()).containsExactly("Представляващият Иван Иванов е починал.");
    }

    @Test
    void incapacitated_representative_is_a_note() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890")));
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.INCAPACITATED);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.notes()).containsExactly("Представляващият Иван Иванов е поставен под запрещение.");
    }

    @Test
    void proposes_new_regix_representatives_when_tr_lists_a_new_manager() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"), manager("2222222222")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(proposedIds(item)).containsExactlyInAnyOrder("1234567890", "2222222222");
        assertThat(item.changes()).containsExactly(
                new RepresentativeChange(RepresentativeChange.Kind.ADDED, "EGN", "2222222222", "Иван Иванов", null));
    }

    @Test
    void proposal_drops_regix_representative_no_longer_listed_and_never_contains_manual_ones() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890"), manualRep("5555555555")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("2222222222")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(proposedIds(item)).containsExactly("2222222222");
        assertThat(item.changes()).extracting(RepresentativeChange::kind, RepresentativeChange::identifier)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(RepresentativeChange.Kind.ADDED, "2222222222"),
                        org.assertj.core.groups.Tuple.tuple(RepresentativeChange.Kind.REMOVED, "1234567890"));
    }

    @Test
    void empty_tr_response_proposes_no_change() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE)); // намерено ЮЛ, но 0 представители в отговора
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
        // все пак препроверява ЖИВ/умрял на изходния (несинхронизиран) представител
        verify(checkRegistrySubjectStatus).checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR);
    }

    @Test
    void renamed_representative_is_reported_with_previous_name() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        Manager correctedName = new Manager("1234567890", "EGN", PersonName.ofFullName("Иван Коригиран"), "Управител");
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, correctedName));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        Person rep = item.proposedRegixRepresentatives().orElseThrow().get(0);
        assertThat(rep.givenName()).isEqualTo("Иван");
        assertThat(rep.familyName()).isEqualTo("Коригиран");
        assertThat(item.changes()).containsExactly(new RepresentativeChange(
                RepresentativeChange.Kind.RENAMED, "EGN", "1234567890", "Иван Коригиран", "Иван Иванов"));
    }

    @Test
    void deduplicates_tr_managers_sharing_the_same_identifier() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("2222222222"), manager("2222222222")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(proposedIds(item)).containsExactly("2222222222");
    }

    @Test
    void deregisters_when_principal_is_reported_deceased() {
        setUp();
        RegistryRecord record = naturalPersonRecordWithPrincipal("1234567890", "9876543210");
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.ACTIVE);
        when(checkRegistrySubjectStatus.checkNaturalPerson(record.id(), "9876543210", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.DECEASED);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.deregistrationReason()).isPresent();
    }

    @Test
    void plan_has_no_side_effects() {
        setUp();
        ChangeParticulars changeParticulars = mock(ChangeParticulars.class);
        DeregisterRegistryRecord deregisterRegistryRecord = mock(DeregisterRegistryRecord.class);
        RegistryRecord syncRecord = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(syncRecord.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("2222222222")));
        allRepresentativesActive(syncRecord);
        RegistryRecord deceased = naturalPersonRecord("1234567890");
        when(checkRegistrySubjectStatus.checkNaturalPerson(deceased.id(), "1234567890", "EGN", ACTOR))
                .thenReturn(RegistrySubjectStatus.DECEASED);

        assertThat(planner.plan(RUN, syncRecord, ACTOR)).hasValueSatisfying(i -> assertThat(i.actionable()).isTrue());
        assertThat(planner.plan(RUN, deceased, ACTOR)).hasValueSatisfying(i -> assertThat(i.actionable()).isTrue());

        verifyNoInteractions(changeParticulars, deregisterRegistryRecord);
    }

    private static Manager foreigner(String birthDate, String fullName) {
        return new Manager(birthDate, "OTHER", PersonName.ofFullName(fullName), "Управител");
    }

    private static Person foreignRegixRep(String birthDate, String given, String family) {
        return new Person("OTHER", birthDate, given, Optional.empty(), family, Optional.of("REGIX"));
    }

    @Test
    void two_foreigners_with_same_birth_date_are_kept_separately() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("1975-08-02", "Жолт Бакшай"), foreigner("1975-08-02", "Ян Ковач")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.proposedRegixRepresentatives().orElseThrow()).extracting(Person::givenName)
                .containsExactlyInAnyOrder("Иван", "Жолт", "Ян");
    }

    @Test
    void foreigner_keeps_manually_filled_birth_date_when_registry_has_none() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123",
                List.of(regixRep("1234567890"), foreignRegixRep("1975-08-02", "Жолт", "Бакшай")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("", "Жолт  Бакшай")));
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
    }

    @Test
    void foreigner_from_registry_is_added_with_other_type() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("", "Жолт Бакшай")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        Person added = item.proposedRegixRepresentatives().orElseThrow().stream()
                .filter(p -> p.givenName().equals("Жолт")).findFirst().orElseThrow();
        assertThat(added.identifierType()).isEqualTo("OTHER");
        assertThat(added.source()).contains("REGIX");
    }

    @Test
    void nameless_foreigner_is_not_proposed() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        new Manager("1975-08-02", "OTHER", PersonName.empty(), "Управител")));
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
    }

    @Test
    void added_foreigner_matching_manual_one_gets_replacement_note() {
        setUp();
        Person manual = new Person("OTHER", "1975-08-02", "Жолт", Optional.empty(), "Бакшай", Optional.of("MANUAL"));
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890"), manual));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("1975-08-02", "Жолт Бакшай")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.notes()).contains("Ръчно въведеният представляващ Жолт Бакшай ще бъде заменен с данните от регистъра.");
    }

    @Test
    void foreigner_birth_date_change_is_reported() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123",
                List.of(regixRep("1234567890"), foreignRegixRep("1975-08-02", "Жолт", "Бакшай")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("1976-01-01", "Жолт Бакшай")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.changes()).singleElement().satisfies(c -> {
            assertThat(c.kind()).isEqualTo(ReconciliationItem.RepresentativeChange.Kind.BIRTH_DATE_CHANGED);
            assertThat(c.identifier()).isEqualTo("1976-01-01");
            assertThat(c.fullName()).isEqualTo("Жолт Бакшай");
        });
        assertThat(item.notes()).contains("Променена дата на раждане на Жолт Бакшай: 1975-08-02 → 1976-01-01.");
    }

    @Test
    void foreign_representatives_are_not_checked_against_civil_registry() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123",
                List.of(regixRep("1234567890"), foreignRegixRep("1975-08-02", "Жолт", "Бакшай")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        foreigner("1975-08-02", "Жолт Бакшай")));
        allRepresentativesActive(record);

        planner.plan(RUN, record, ACTOR);

        verify(checkRegistrySubjectStatus).checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR);
        verify(checkRegistrySubjectStatus, never()).checkNaturalPerson(eq(record.id()), eq("1975-08-02"), any(), eq(ACTOR));
    }

    @Test
    void a_foreign_legal_entity_is_not_looked_up_in_the_bulgarian_register() {
        setUp();
        RegistryRecord record = legalEntityRecord("RO", "123456789", List.of(manualRep("1234567890")), null);
        when(checkRegistrySubjectStatus.checkLegalEntity(any(), any(), any()))
                .thenReturn(foundStatus(RegistrySubjectStatus.DELETED, manager("9999999999")));
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
        verify(checkRegistrySubjectStatus, never()).checkLegalEntity(any(), any(), any());
        verify(checkRegistrySubjectStatus).checkNaturalPerson(record.id(), "1234567890", "EGN", ACTOR);
    }

    @Test
    void a_foreign_principal_company_is_not_looked_up_in_the_bulgarian_register() {
        setUp();
        EntityIdentity foreignCompany = new EntityIdentity("RO", "ONRC", "123456789", "ACME SRL");
        RegistryRecord record = legalEntityRecord("BG", "BG123", List.of(manualRep("1234567890")),
                new LegalEntityPrincipal(foreignCompany));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(new LegalEntityStatus(RegistrySubjectStatus.ACTIVE, false, List.of()));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "123456789", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.DELETED));
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
        verify(checkRegistrySubjectStatus, never()).checkLegalEntity(record.id(), "123456789", ACTOR);
    }

    @Test
    void a_birth_date_is_never_sent_to_the_civil_registry_for_the_subject_or_principal() {
        setUp();
        Person foreigner = new Person("OTHER", "1975-08-02", "Жолт", Optional.empty(), "Бакшай");
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                new NaturalPersonParticulars(foreigner, "z@example.hu", "+359888000000", Optional.empty()),
                new NaturalPersonPrincipal(foreigner), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 3), null, null, null);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
        verifyNoInteractions(checkRegistrySubjectStatus);
    }

    /** Регистърът пише „LNCh“, партидата — „LNZ“ (или стар запис „LNCh“): едно и също лице, без промяна. */
    @ParameterizedTest
    @ValueSource(strings = {"LNZ", "LNCh"})
    void the_registry_spelling_of_a_foreigner_number_is_not_a_change(String storedType) {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(
                new Person(storedType, "1234567890", "Иван", Optional.empty(), "Иванов", Optional.of("REGIX"))));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE,
                        new Manager("1234567890", "LNCh", PersonName.ofFullName("Иван Иванов"), "Управител")));
        allRepresentativesActive(record);

        assertThat(planner.plan(RUN, record, ACTOR)).isEmpty();
    }

    @Test
    void a_representative_added_from_the_registry_gets_the_canonical_type() {
        setUp();
        RegistryRecord record = legalEntityRecord("BG123", List.of(regixRep("1234567890")));
        when(checkRegistrySubjectStatus.checkLegalEntity(record.id(), "BG123", ACTOR))
                .thenReturn(foundStatus(RegistrySubjectStatus.ACTIVE, manager("1234567890"),
                        new Manager("9876543210", "LNCh", PersonName.ofFullName("Ян Ковач"), "Управител")));
        allRepresentativesActive(record);

        ReconciliationItem item = planner.plan(RUN, record, ACTOR).orElseThrow();

        assertThat(item.proposedRegixRepresentatives().orElseThrow()).extracting(Person::identifierType)
                .containsExactlyInAnyOrder("EGN", "LNZ");
    }

    private static Manager manager(String identifier) {
        return new Manager(identifier, "EGN", PersonName.ofFullName("Иван Иванов"), "Управител");
    }

    private static Person regixRep(String identifier) {
        return new Person("EGN", identifier, "Иван", Optional.empty(), "Иванов", Optional.of("REGIX"));
    }

    private static Person manualRep(String identifier) {
        return new Person("EGN", identifier, "Мария", Optional.empty(), "Петрова", Optional.of("MANUAL"));
    }

    private static final List<String> POLICY_AREAS = List.of("09");
    private static final List<String> AREA_OF_INTEREST = List.of("1400");
    private static final List<DraftActReference> DRAFT_ACTS =
            List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п"));
    private static final Instant MODIFIED = Instant.parse("2026-11-01T10:00:00Z");

    private static RegistryRecord naturalPersonRecord(String nationalId) {
        Person person = new Person("EGN", nationalId, "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(
                person, "ivan@example.bg", "+359888000000", Optional.empty());
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 1), null, null, null,
                null, MODIFIED);
    }

    private static RegistryRecord naturalPersonRecordWithPrincipal(String nationalId, String principalNationalId) {
        Person person = new Person("EGN", nationalId, "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(
                person, "ivan@example.bg", "+359888000000", Optional.empty());
        Person principal = new Person("EGN", principalNationalId, "Стефан", Optional.empty(), "Стефанов");
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, new NaturalPersonPrincipal(principal), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 8), null, null, null);
    }

    private static RegistryRecord legalEntityRecord(String registrationCode, List<Person> representatives) {
        return legalEntityRecord("BG", registrationCode, representatives, null);
    }

    private static RegistryRecord legalEntityRecord(String country, String registrationCode,
                                                    List<Person> representatives, Principal principal) {
        EntityIdentity identity = new EntityIdentity(country, "Агенция по вписванията", registrationCode, "ACME EOOD");
        Particulars particulars = new LegalEntityParticulars(
                identity, representatives, "acme@example.bg", "+359888000000", 1);
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY,
                particulars, principal, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS,
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 2), null, null, null);
    }
}
