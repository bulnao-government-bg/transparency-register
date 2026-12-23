package bg.bulnao.trbg.m01.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegistryRecordTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;
    private static final List<String> POLICY_AREAS = List.of("09"); // Икономика и индустрия
    private static final List<String> AREA_OF_INTEREST = List.of("1400"); // Министерство на правосъдието
    private static final List<DraftActReference> DRAFT_ACTS = List.of(
            new DraftActReference("SIGNNA", Optional.of("54-354-01-12"), Optional.empty(), "ЗИД на ЗППИ"));
    private static final String EBK_CODE = "0500"; // Сметна палата (ЕБК)

    private static NaturalPersonParticulars sampleParticulars() {
        Person person = new Person("EGN", "1234567890", "Иван", Optional.empty(), "Иванов");
        return new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
    }

    private static RegistryRecord.Submission submitSample(Actor actor) {
        return RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(), null,
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, actor);
    }

    @Test
    void submit_creates_record_in_DRAFT_status() {
        RegistryRecord.Submission submission = submitSample(ACTOR);

        assertThat(submission.record().status()).isEqualTo(RegistrationStatus.DRAFT);
        assertThat(submission.event().entryType()).isEqualTo(EntryType.NATURAL_PERSON);
    }

    @Test
    void register_directly_from_DRAFT_is_allowed_per_chl6_al3() {
        RegistryRecord record = submitSample(ACTOR).record();

        var event = record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 1), ACTOR);

        assertThat(record.status()).isEqualTo(RegistrationStatus.REGISTERED);
        assertThat(record.registrationNumber()).contains(RegistrationNumber.generate(2026, EBK_CODE, 1, 1));
        assertThat(event.registrationNumber().value()).isEqualTo("2605000010000012");
    }

    @Test
    void requested_corrections_can_be_made_in_the_data() {
        RegistryRecord record = submitSample(ACTOR).record();
        record.markUnderReview(ACTOR);
        record.requestCorrections("Поправете е-пощата", ACTOR);
        var fixed = new NaturalPersonParticulars(((NaturalPersonParticulars) sampleParticulars()).person(),
                "new@example.bg", "+359888000000", Optional.empty());

        record.changeParticulars(fixed, Optional.empty(), POLICY_AREAS, AREA_OF_INTEREST, ACTOR);

        assertThat(record.particulars().email()).isEqualTo("new@example.bg");
        assertThat(record.status()).isEqualTo(RegistrationStatus.CORRECTIONS_REQUESTED);
    }

    @Test
    void official_deregistration_requires_a_reason() {
        RegistryRecord record = submitSample(ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 1), ACTOR);

        assertThatThrownBy(() -> record.deregisterOfficially(" ", ACTOR)).isInstanceOf(DomainException.class);
        assertThat(record.status()).isEqualTo(RegistrationStatus.REGISTERED);
    }

    @Test
    void cannot_change_particulars_before_registration() {
        RegistryRecord record = submitSample(ACTOR).record();

        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(), Optional.empty(), POLICY_AREAS, AREA_OF_INTEREST, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void deregister_by_request_sets_status_date_and_reason() {
        RegistryRecord record = submitSample(ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 2), ACTOR);

        var event = record.deregisterByRequest(ACTOR);

        assertThat(record.status()).isEqualTo(RegistrationStatus.DEREGISTERED);
        assertThat(record.deregistrationType()).contains(DeregistrationType.BY_REQUEST);
        assertThat(record.deregisteredAt()).contains(event.occurredAt());
        assertThat(record.deregistrationReason()).contains(event.reason());
    }

    @Test
    void was_registered_on_covers_registration_day_until_day_before_deregistration() {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Sofia"));
        RegistryRecord record = registeredRecordLastModified(java.time.Instant.now())
                .withLifecycle(java.time.Instant.now().minus(30, java.time.temporal.ChronoUnit.DAYS), null, null);
        assertThat(record.wasRegisteredOn(today.minusDays(29))).isTrue();
        assertThat(record.wasRegisteredOn(today.minusDays(40))).isFalse();

        record.deregisterByRequest(ACTOR);
        assertThat(record.wasRegisteredOn(today.minusDays(1))).isTrue();
        assertThat(record.wasRegisteredOn(today)).isFalse();
    }

    private static RegistryRecord registeredRecordLastModified(java.time.Instant lastModifiedAt) {
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON, sampleParticulars(),
                null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.REGISTERED,
                RegistrationNumber.generate(2026, EBK_CODE, 1, 1), null, null, null, null, lastModifiedAt);
    }

    @Test
    void full_review_path_via_authorized_person() {
        RegistryRecord record = submitSample(ACTOR).record();

        record.markUnderReview(ACTOR);
        assertThat(record.status()).isEqualTo(RegistrationStatus.UNDER_REVIEW);

        record.requestCorrections("Липсва декларация по чл. 5, ал. 7", ACTOR);
        assertThat(record.status()).isEqualTo(RegistrationStatus.CORRECTIONS_REQUESTED);

        // Представителят подава наново коригирана декларация — обратно на преглед.
        record.markUnderReview(ACTOR);
        assertThat(record.status()).isEqualTo(RegistrationStatus.UNDER_REVIEW);
        record.requestCorrections("Все още липсва подпис", ACTOR);

        var deletedEvent = record.deleteSubmissionData("Нередовностите не са отстранени в срок", ACTOR);
        assertThat(record.status()).isEqualTo(RegistrationStatus.SUBMISSION_DATA_DELETED);
        assertThat(deletedEvent.reason()).contains("срок");
    }

    @Test
    void entryType_mismatch_with_particulars_is_rejected() {
        assertThatThrownBy(() -> RegistryRecord.submit(EntryType.LEGAL_ENTITY, sampleParticulars(), null,
                POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void policyAreas_must_not_be_empty_per_spec_cardinality_1_star() {
        assertThatThrownBy(() -> RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(), null,
                List.of(), AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void changeParticulars_updates_policyAreas_and_areaOfInterest() {
        RegistryRecord record = submitSample(ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 3), ACTOR);

        List<String> newPolicyAreas = List.of("11"); // друга сфера на дейност
        List<String> newAreaOfInterest = List.of("1500"); // друга област на интерес
        record.changeParticulars(sampleParticulars(), Optional.empty(), newPolicyAreas, newAreaOfInterest, ACTOR);

        assertThat(record.policyAreas()).isEqualTo(newPolicyAreas);
        assertThat(record.areaOfInterest()).isEqualTo(newAreaOfInterest);
    }

    @Test
    void changeParticulars_rejects_empty_policyAreas_or_areaOfInterest() {
        RegistryRecord record = submitSample(ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 4), ACTOR);

        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(), Optional.empty(), List.of(), AREA_OF_INTEREST, ACTOR))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(), Optional.empty(), POLICY_AREAS, List.of(), ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void principal_present_means_declPayFree_PAY() {
        Person payer = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        RegistryRecord.Submission submission = RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(),
                new NaturalPersonPrincipal(payer), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR);

        assertThat(submission.record().principal()).isPresent();
        assertThat(submission.record().principal().get()).isInstanceOf(NaturalPersonPrincipal.class);
    }

    @Test
    void changeParticulars_can_update_principal_fields_of_the_same_kind() {
        Person payer = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        RegistryRecord record = RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(),
                new NaturalPersonPrincipal(payer), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 5), ACTOR);

        Person renamedPayer = new Person("EGN", "9876543210", "Петър", Optional.of("Х"), "Петров");
        record.changeParticulars(sampleParticulars(), Optional.of(new NaturalPersonPrincipal(renamedPayer)),
                POLICY_AREAS, AREA_OF_INTEREST, ACTOR);

        assertThat(record.principal()).contains(new NaturalPersonPrincipal(renamedPayer));
    }

    @Test
    void changeParticulars_rejects_changing_the_kind_of_principal() {
        Person payer = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        RegistryRecord record = RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(),
                new NaturalPersonPrincipal(payer), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 6), ACTOR);

        EntityIdentity newPrincipalIdentity = new EntityIdentity("BG", "Агенция по вписванията", "BG999", "OTHER EOOD");
        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(),
                Optional.of(new LegalEntityPrincipal(newPrincipalIdentity)), POLICY_AREAS, AREA_OF_INTEREST, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void changeParticulars_rejects_removing_an_existing_principal() {
        Person payer = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        RegistryRecord record = RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(),
                new NaturalPersonPrincipal(payer), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 7), ACTOR);

        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(), Optional.empty(),
                POLICY_AREAS, AREA_OF_INTEREST, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void changeParticulars_rejects_reassigning_the_principal_to_a_different_identifier_of_the_same_kind() {
        Person payer = new Person("EGN", "9876543210", "Петър", Optional.empty(), "Петров");
        RegistryRecord record = RegistryRecord.submit(EntryType.NATURAL_PERSON, sampleParticulars(),
                new NaturalPersonPrincipal(payer), POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, null, ACTOR).record();
        record.register(RegistrationNumber.generate(2026, EBK_CODE, 1, 8), ACTOR);

        // Различен ЕГН, но същия вид (NaturalPersonPrincipal) — не бива да мине само защото
        // класът съвпада (виж код ревюто от 2026-09-12).
        Person differentPayer = new Person("EGN", "0000000000", "Петър", Optional.empty(), "Петров");
        assertThatThrownBy(() -> record.changeParticulars(sampleParticulars(),
                Optional.of(new NaturalPersonPrincipal(differentPayer)), POLICY_AREAS, AREA_OF_INTEREST, ACTOR))
                .isInstanceOf(DomainException.class);
    }

    private static final String VALID_EGN = "9005171234"; // checksum-валиден, виж BgNationalIdentifiersTest

    @Test
    void isAccessibleBy_true_when_accountId_matches() {
        UUID accountId = UUID.randomUUID();
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                sampleParticulars(), null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.DRAFT,
                null, null, accountId, null);

        assertThat(record.isAccessibleBy(accountId, "irrelevant")).isTrue();
    }

    @Test
    void isAccessibleBy_true_when_natural_person_identity_matches_even_with_different_account() {
        Person person = new Person("EGN", VALID_EGN, "Мария", Optional.empty(), "Петрова");
        NaturalPersonParticulars particulars =
                new NaturalPersonParticulars(person, "m@example.bg", "+359888000000", Optional.empty());
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.DRAFT,
                null, null, UUID.randomUUID(), null);

        assertThat(record.isAccessibleBy(UUID.randomUUID(), VALID_EGN)).isTrue();
    }

    @Test
    void isAccessibleBy_false_when_identifier_value_matches_but_type_differs() {
        Person person = new Person("LNZ", VALID_EGN, "Мария", Optional.empty(), "Петрова"); // съхранено като ЛНЧ
        NaturalPersonParticulars particulars =
                new NaturalPersonParticulars(person, "m@example.bg", "+359888000000", Optional.empty());
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.DRAFT,
                null, null, UUID.randomUUID(), null);

        // VALID_EGN се разпознава като тип "EGN" (checksum-валиден) — записът го пази като
        // "LNZ" → стойността съвпада, типът не, значи НЕ е достъп.
        assertThat(record.isAccessibleBy(UUID.randomUUID(), VALID_EGN)).isFalse();
    }

    @Test
    void isAccessibleBy_true_when_legal_entity_representative_matches() {
        Person rep = new Person("LNZ", "1234567890", "Николай", Optional.empty(), "Стоянов");
        LegalEntityParticulars particulars = new LegalEntityParticulars(
                new EntityIdentity("BG", "Агенция по вписванията", "175123456", "Интерес ЕООД"),
                List.of(rep), "office@interes.bg", "+359888999000", 1);
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY,
                particulars, null, POLICY_AREAS, AREA_OF_INTEREST, DRAFT_ACTS, RegistrationStatus.DRAFT,
                null, null, UUID.randomUUID(), null);

        assertThat(record.isAccessibleBy(UUID.randomUUID(), "1234567890")).isTrue();
    }

    @Test
    void isAccessibleBy_false_when_no_match() {
        RegistryRecord record = submitSample(ACTOR).record();

        assertThat(record.isAccessibleBy(UUID.randomUUID(), VALID_EGN)).isFalse();
    }

    @Test
    void sealDeclaration_records_hash_and_can_be_read_back() {
        RegistryRecord record = submitSample(ACTOR).record();

        var event = record.sealDeclaration("abc123hash", ACTOR);

        assertThat(record.sealedDeclarationHash()).contains("abc123hash");
        assertThat(event.aggregateId()).isEqualTo(record.id());
    }

    @Test
    void sealDeclaration_overwrites_previous_hash_on_regeneration() {
        RegistryRecord record = submitSample(ACTOR).record();

        record.sealDeclaration("first-hash", ACTOR);
        record.sealDeclaration("second-hash", ACTOR);

        assertThat(record.sealedDeclarationHash()).contains("second-hash");
    }

    @Test
    void sealedDeclarationHash_empty_before_any_seal() {
        RegistryRecord record = submitSample(ACTOR).record();

        assertThat(record.sealedDeclarationHash()).isEmpty();
    }
}
