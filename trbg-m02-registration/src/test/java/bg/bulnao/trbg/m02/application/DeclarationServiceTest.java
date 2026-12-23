package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.CompleteRegistration;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.ReviewSubmission;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.Declaration;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration.Attachment;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration.Outcome;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration.SignedDeclaration;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration.Status;
import bg.bulnao.trbg.m02.port.out.DeclarationRepository;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository.Seal;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import bg.bulnao.trbg.m08.port.out.QualifiedSignatureValidationPort;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject.SubjectStatus;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

class DeclarationServiceTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;
    private static final String IVAN = "1234567890";
    private static final String PETAR = "1111111111";
    private static final byte[] DOC = "%PDF-1.7 doc".getBytes();
    private static final Person IVAN_P = new Person("EGN", IVAN, "Иван", Optional.empty(), "Иванов", Optional.of("REGIX"));
    private static final Person PETAR_P = new Person("EGN", PETAR, "Петър", Optional.empty(), "Петров", Optional.of("REGIX"));

    /** Мокове + услугата; печатът на всеки подписващ е "hash-<ЕГН>". */
    private static final class Fx {
        final RegistryRecord record;
        final QualifiedSignatureValidationPort validation = mock(QualifiedSignatureValidationPort.class);
        final CompleteRegistration complete = mock(CompleteRegistration.class);
        final ReviewSubmission review = mock(ReviewSubmission.class);
        final DeclarationRepository declarations = mock(DeclarationRepository.class);
        final DeclarationSealRepository seals = mock(DeclarationSealRepository.class);
        final AppendJournalEntry journal = mock(AppendJournalEntry.class);
        final bg.bulnao.trbg.m12.port.in.ReadJournal readJournal = mock(bg.bulnao.trbg.m12.port.in.ReadJournal.class);
        final SendNotification notification = mock(SendNotification.class);
        final LookupRegistrySubject lookup = mock(LookupRegistrySubject.class);
        final EmailSenderPort email = mock(EmailSenderPort.class);
        final FindRegistryRecord find = mock(FindRegistryRecord.class);
        final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        final DeclarationService service;

        Fx(RegistryRecord record, String alertTo) {
            this.record = record;
            when(find.findById(record.id())).thenReturn(Optional.of(record));
            when(validation.signedRevision(any())).thenAnswer(i -> i.getArgument(0));
            when(validation.validate(any(), any(), any(), any()))
                    .thenReturn(SignatureValidationResult.valid(IVAN, Instant.now()));
            when(complete.register(any(), any())).thenReturn(RegistrationNumber.generate(2026, "0500", 1, 1));
            when(seals.find(any(), any())).thenAnswer(i ->
                    Optional.of(new Seal("hash-" + i.getArgument(1), new byte[]{9}, Instant.now())));
            when(lookup.checkPersonAlive(any(), any(), any(), any())).thenReturn(SubjectStatus.OK);
            when(lookup.checkEntityAlive(any(), any(), any()))
                    .thenReturn(new LookupRegistrySubject.EntityStatus(SubjectStatus.OK, false, List.of()));
            service = new DeclarationService(validation, find, complete, review, declarations, seals, journal,
                    notification, lookup, email, readJournal, transactions, alertTo);
        }

        Fx(RegistryRecord record) {
            this(record, "");
        }

        /** Към RegiX отива номерът на акаунта, не ЕГН на подателя. */
        void verifyRegixOperator() {
            var ctx = org.mockito.ArgumentCaptor.forClass(bg.bulnao.trbg.m09.domain.LookupContext.class);
            verify(lookup).checkPersonAlive(any(), any(), ctx.capture(), any());
            assertThat(ctx.getValue().operatorReference()).isEqualTo(ACCOUNT.toString());
        }

        Fx entity(SigningInfo info, String... ids) {
            when(lookup.checkEntityAlive(any(), any(), any())).thenReturn(
                    new LookupRegistrySubject.EntityStatus(SubjectStatus.OK, true, List.of(ids), info));
            return this;
        }

        Outcome submit(DeclarantCapacity cap, Optional<byte[]> auth, List<Attachment> att, String... signers) {
            var decls = Arrays.stream(signers).map(s -> new SignedDeclaration(s, DOC)).toList();
            return service.submit(record.id(), cap, "Име", "ЕГН", decls, auth, att, ACCOUNT, ACTOR);
        }

        Outcome self(String... signers) {
            return submit(DeclarantCapacity.SELF, Optional.empty(), List.of(), signers);
        }

        Outcome send(String... signers) {
            return submit(DeclarantCapacity.LEGAL_REPRESENTATIVE, Optional.empty(), List.of(), signers);
        }
    }

    private static SigningInfo severally() {
        return new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.SEVERALLY, 2, List.of(IVAN, PETAR));
    }

    private static SigningInfo jointly() {
        return new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.JOINTLY, 2, List.of(IVAN, PETAR));
    }

    private static Fx twoReps(SigningInfo info) {
        return new Fx(legalEntityRecord(List.of(IVAN_P, PETAR_P))).entity(info, IVAN, PETAR);
    }

    // ---- мрежови извиквания извън транзакцията ----

    @Test
    void regix_and_signature_checks_run_before_the_transaction_starts() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        fx.self(IVAN);
        fx.verifyRegixOperator();
        var order = inOrder(fx.lookup, fx.validation, fx.transactions, fx.journal, fx.declarations);
        order.verify(fx.lookup).checkPersonAlive(any(), any(), any(), any());
        order.verify(fx.validation).validate(any(), any(), any(), any());
        order.verify(fx.transactions).getTransaction(any());
        order.verify(fx.journal).lockChain(fx.record.id());
        order.verify(fx.declarations).save(any());
        order.verify(fx.transactions).commit(any());
    }

    @Test
    void refuses_when_the_record_was_changed_during_the_checks() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        RegistryRecord changed = mock(RegistryRecord.class);
        when(changed.status()).thenReturn(RegistrationStatus.DRAFT);
        when(changed.lastModifiedAt()).thenReturn(Instant.now());
        when(fx.find.findById(fx.record.id())).thenReturn(Optional.of(fx.record), Optional.of(changed));
        assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class).hasMessageContaining("променена");
        verify(fx.declarations, never()).save(any());
        verifyNoInteractions(fx.complete, fx.review);
    }

    @Test
    void refuses_when_the_record_was_registered_or_deleted_during_the_checks() {
        for (Optional<RegistryRecord> now : List.of(Optional.<RegistryRecord>empty(),
                Optional.of(naturalPersonRecord(RegistrationStatus.REGISTERED)))) {
            Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
            when(fx.find.findById(fx.record.id())).thenReturn(Optional.of(fx.record), now);
            assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class).hasMessageContaining("променена");
            verify(fx.declarations, never()).save(any());
        }
    }

    // ---- ФЛ ----

    @Test
    void validates_and_stores_the_signed_revision_not_the_uploaded_file() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        byte[] revision = {7};
        when(fx.validation.signedRevision(DOC)).thenReturn(revision);

        fx.self(IVAN);

        verify(fx.validation).validate(same(revision), any(), any(), any());
        ArgumentCaptor<Declaration> saved = ArgumentCaptor.forClass(Declaration.class);
        verify(fx.declarations).save(saved.capture());
        assertThat(saved.getValue().signatures().get(0).document()).isEqualTo(revision);
    }

    @Test
    void registers_directly_when_natural_person_signs() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        assertThat(fx.self(IVAN).status()).isEqualTo(Status.REGISTERED);
        verify(fx.complete).register(fx.record.id(), ACTOR);
        verifyNoInteractions(fx.review);
    }

    @Test
    void sends_to_review_when_authorized_person_and_signature_valid() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        var o = fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.of(DOC), List.of(), IVAN);
        assertThat(o.status()).isEqualTo(Status.UNDER_REVIEW);
        assertThat(o.reviewReason()).isPresent();
        verify(fx.review).markUnderReview(fx.record.id(), ACTOR);
        verifyNoInteractions(fx.complete);
    }

    @Test
    void corrections_resubmission_goes_back_to_review_and_notifies_officer() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.CORRECTIONS_REQUESTED));
        assertThat(fx.self(IVAN).status()).isEqualTo(Status.UNDER_REVIEW);
        verify(fx.review).markUnderReview(fx.record.id(), ACTOR);
        verify(fx.notification).sendRaw(eq(Optional.of(new bg.bulnao.trbg.m10.domain.NotificationTarget.ForRole(
                Actor.Role.AUDIT_OFFICE_OFFICIAL))), any(), any(), eq("Коригирана декларация за преглед"), any(), eq(ACTOR));
        verifyNoInteractions(fx.complete);
    }

    @Test
    void corrections_resubmission_after_the_deadline_is_refused() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.CORRECTIONS_REQUESTED));
        Instant longAgo = Instant.now().minus(java.time.Duration.ofDays(12));
        when(fx.readJournal.readChain(fx.record.id())).thenReturn(List.of(bg.bulnao.trbg.m12.domain.JournalRecord.restore(
                java.util.UUID.randomUUID(), fx.record.id(), "CorrectionsRequested", "{}", ACTOR, longAgo,
                bg.bulnao.trbg.kernel.QualifiedTimestamp.mock(longAgo), null, "hash")));

        assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class).hasMessageContaining("изтече");
        verifyNoInteractions(fx.validation, fx.review, fx.complete);
    }

    private static Declaration accepted(Fx fx, Instant at, String... signers) {
        var ok = SignatureValidationResult.valid("x", at);
        return new Declaration(RegistryIdentifier.generate(), fx.record.id(), "Име", "ЕГН", DeclarantCapacity.AUTHORIZED_PERSON,
                SignatureFormat.PADES, ok, at, Optional.of(new byte[]{5}), Optional.empty(),
                Arrays.stream(signers).map(s -> new bg.bulnao.trbg.m02.domain.DeclarationSignature(
                        RegistryIdentifier.generate(), s, "Подписал", ok, new byte[]{6})).toList(),
                List.of(new bg.bulnao.trbg.m02.domain.DeclarationAttachment(RegistryIdentifier.generate(),
                        Optional.of("Старо"), new byte[]{7})));
    }

    private static Fx correcting(Instant submittedAt) {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.CORRECTIONS_REQUESTED));
        var previous = accepted(fx, submittedAt, IVAN);
        when(fx.declarations.findLatestAccepted(fx.record.id())).thenReturn(Optional.of(previous));
        return fx;
    }

    @Test
    void corrections_with_unchanged_data_need_only_the_requested_documents() {
        Fx fx = correcting(Instant.now().minusSeconds(3600));

        var o = fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.empty(), List.of(pdf()));

        assertThat(o.status()).isEqualTo(Status.UNDER_REVIEW);
        assertThat(o.reviewReason().orElseThrow()).contains("допълнителни документи");
        verifyNoInteractions(fx.validation);
        verify(fx.review).markUnderReview(fx.record.id(), ACTOR);
        verify(fx.notification).sendRaw(any(), any(), any(), eq("Допълнителни документи за преглед"),
                argThat(body -> body.contains("„Протокол“") && !body.contains("„Старо“")), eq(ACTOR));
        ArgumentCaptor<Declaration> saved = ArgumentCaptor.forClass(Declaration.class);
        verify(fx.declarations).save(saved.capture());
        assertThat(saved.getValue().isAccepted()).isTrue();
        assertThat(saved.getValue().signatures()).singleElement()
                .satisfies(s -> assertThat(s.document()).isEqualTo(new byte[]{6}));
        assertThat(saved.getValue().authorizationDocument()).contains(new byte[]{5});
        assertThat(saved.getValue().attachments()).extracting(a -> a.description().orElse(""))
                .containsExactly("Протокол", "Старо");
    }

    @Test
    void corrections_after_a_data_change_need_a_newly_signed_declaration() {
        Fx fx = correcting(Instant.now().minusSeconds(3600));
        Instant changed = Instant.now().minusSeconds(60);
        when(fx.readJournal.readChain(fx.record.id())).thenReturn(List.of(bg.bulnao.trbg.m12.domain.JournalRecord.restore(
                UUID.randomUUID(), fx.record.id(), "ParticularsChanged", "{}", ACTOR, changed,
                bg.bulnao.trbg.kernel.QualifiedTimestamp.mock(changed), null, "hash")));

        assertThatThrownBy(() -> fx.submit(DeclarantCapacity.SELF, Optional.empty(), List.of(pdf())))
                .isInstanceOf(DomainException.class).hasMessageContaining("не важи за текущите данни");
        verify(fx.declarations, never()).save(any());

        assertThat(fx.submit(DeclarantCapacity.SELF, Optional.empty(), List.of(), IVAN).status())
                .isEqualTo(Status.UNDER_REVIEW);
    }

    @Test
    void corrections_without_any_file_are_refused() {
        Fx fx = correcting(Instant.now().minusSeconds(3600));
        assertThatThrownBy(() -> fx.self()).isInstanceOf(DomainException.class).hasMessageContaining("поне един документ");
        verify(fx.declarations, never()).save(any());
    }

    @Test
    void the_first_submission_cannot_be_only_documents() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        assertThatThrownBy(() -> fx.submit(DeclarantCapacity.SELF, Optional.empty(), List.of(pdf())))
                .isInstanceOf(DomainException.class).hasMessageContaining("подписана декларация");
    }

    @Test
    void rejects_when_signature_validation_fails() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        when(fx.validation.validate(any(), any(), any(), any()))
                .thenReturn(SignatureValidationResult.invalid(IVAN, Instant.now(), "хешът не съвпада"));
        assertThat(fx.self(IVAN).status()).isEqualTo(Status.REJECTED);
        verify(fx.declarations).save(any());
        verifyNoInteractions(fx.complete, fx.review);
    }

    @Test
    void rejects_when_signer_was_never_sealed() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        when(fx.seals.find(any(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class).hasMessageContaining("отново");
        verifyNoInteractions(fx.validation);
        verify(fx.declarations, never()).save(any());
    }

    @Test
    void refuses_empty_and_duplicate_declarations() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        assertThatThrownBy(() -> fx.self()).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> fx.self(IVAN, IVAN)).isInstanceOf(DomainException.class);
        verify(fx.declarations, never()).save(any());
    }

    @Test
    void rejects_before_signature_check_when_declarant_is_reported_deceased() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT));
        when(fx.lookup.checkPersonAlive(any(), any(), any(), any())).thenReturn(SubjectStatus.TERMINAL);
        assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class)
                .hasMessageContaining("прекратен статус");
        verifyNoInteractions(fx.validation, fx.complete, fx.review);
    }

    @Test
    void blocks_and_alerts_admin_when_regix_is_unavailable_during_the_check() {
        Fx fx = new Fx(naturalPersonRecord(RegistrationStatus.DRAFT), "admin@bulnao.government.bg");
        when(fx.lookup.checkPersonAlive(any(), any(), any(), any())).thenReturn(SubjectStatus.UNAVAILABLE);
        assertThatThrownBy(() -> fx.self(IVAN)).isInstanceOf(DomainException.class)
                .hasMessageContaining("не е достъпна");
        verifyNoInteractions(fx.validation, fx.complete, fx.review);
        verify(fx.email).send(eq("admin@bulnao.government.bg"), any(), any());
    }

    // ---- ЮЛ: spoof/жизненост (непроменено поведение) ----

    @Test
    void rejects_when_a_representative_claimed_as_regix_confirmed_is_not_in_the_actual_tr_response() {
        Fx fx = new Fx(legalEntityRecord(List.of(PETAR_P))).entity(SigningInfo.UNKNOWN, "9999999999");
        assertThatThrownBy(() -> fx.send(PETAR)).isInstanceOf(DomainException.class)
                .hasMessageContaining("Петър Петров").hasMessageContaining("не фигурира");
        verifyNoInteractions(fx.validation, fx.complete, fx.review);
    }

    @Test
    void reports_every_spoofed_representative_instead_of_only_the_first_one_found() {
        Person p2 = new Person("EGN", "2222222222", "Мария", Optional.empty(), "Петрова", Optional.of("REGIX"));
        Fx fx = new Fx(legalEntityRecord(List.of(PETAR_P, p2))).entity(SigningInfo.UNKNOWN, "9999999999");
        assertThatThrownBy(() -> fx.send(PETAR)).isInstanceOf(DomainException.class)
                .hasMessageContaining("Петър Петров").hasMessageContaining("Мария Петрова");
    }

    @Test
    void falls_back_to_aliveness_check_when_tr_confirms_the_entity_but_returns_no_representatives() {
        Fx fx = new Fx(legalEntityRecord(List.of(PETAR_P)));
        // found=true, но без ЕГН-та — потвърждаването пада към проверка за жив/умрял
        var info = new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.SEVERALLY, 1, List.of(PETAR));
        when(fx.lookup.checkEntityAlive(any(), any(), any()))
                .thenReturn(new LookupRegistrySubject.EntityStatus(SubjectStatus.OK, true, List.of(), info));
        assertThat(fx.send(PETAR).status()).isEqualTo(Status.REGISTERED);
        verify(fx.lookup).checkPersonAlive(eq(PETAR), any(), any(), any());
    }

    // ---- ЮЛ: чуждестранни представляващи без ЕГН/ЛНЧ ----

    private static final Person ZSOLT_P =
            new Person("OTHER", "1975-08-02", "Жолт", Optional.empty(), "Бакшай", Optional.of("REGIX"));

    private static Fx foreignFx(String registryBirth, String registryName) {
        Fx fx = new Fx(legalEntityRecord(List.of(ZSOLT_P)));
        var m = new bg.bulnao.trbg.m09.domain.Manager(registryBirth, "OTHER",
                bg.bulnao.trbg.m09.domain.PersonName.ofFullName(registryName), "Управител");
        when(fx.lookup.checkEntityAlive(any(), any(), any())).thenReturn(new LookupRegistrySubject.EntityStatus(
                SubjectStatus.OK, true, List.of(), SigningInfo.UNKNOWN, List.of(m)));
        return fx;
    }

    @Test
    void regix_foreign_representative_matching_registry_is_not_spoofed() {
        Fx fx = foreignFx("1975-08-02", "  жолт   БАКШАЙ ");
        assertThat(fx.send("1975-08-02").status()).isEqualTo(Status.UNDER_REVIEW); // SigningInfo.UNKNOWN
        verify(fx.lookup, never()).checkPersonAlive(any(), any(), any(), any()); // потвърден от ТР
    }

    @Test
    void regix_foreign_representative_with_filled_date_matches_registry_without_date() {
        Fx fx = foreignFx("", "Жолт Бакшай");
        assertThat(fx.send("1975-08-02").status()).isEqualTo(Status.UNDER_REVIEW); // SigningInfo.UNKNOWN
        verify(fx.lookup, never()).checkPersonAlive(any(), any(), any(), any()); // потвърден от ТР
    }

    @Test
    void regix_foreign_representative_name_with_tab_nbsp_and_double_space_still_matches() {
        Fx fx = foreignFx("1975-08-02", "Жолт\t\u00A0\u00A0 Бакшай\u00A0");
        assertThat(fx.send("1975-08-02").status()).isEqualTo(Status.UNDER_REVIEW);
        verify(fx.lookup, never()).checkPersonAlive(any(), any(), any(), any());
    }

    @Test
    void regix_foreign_representative_with_different_registry_date_is_spoofed() {
        Fx fx = foreignFx("1980-01-01", "Жолт Бакшай");
        assertThatThrownBy(() -> fx.send("1975-08-02")).isInstanceOf(DomainException.class)
                .hasMessageContaining("Жолт Бакшай");
    }

    @Test
    void regix_foreign_representative_unknown_to_registry_is_spoofed() {
        Fx fx = foreignFx("1975-08-02", "Друг Човек");
        assertThatThrownBy(() -> fx.send("1975-08-02")).isInstanceOf(DomainException.class)
                .hasMessageContaining("Жолт Бакшай");
    }

    // ---- ЮЛ: N декларации ----

    @Test
    void severally_one_valid_declaration_registers() {
        Fx fx = twoReps(severally());
        assertThat(fx.send(IVAN).status()).isEqualTo(Status.REGISTERED);
        verifyNoInteractions(fx.review);
        // представителите са потвърдени от ТР — не се проверяват поотделно за жив/умрял
        verify(fx.lookup, never()).checkPersonAlive(any(), any(), any(), any());
    }

    @Test
    void jointly_missing_signature_is_refused_and_nothing_saved() {
        Fx fx = twoReps(jointly());
        assertThatThrownBy(() -> fx.send(IVAN)).isInstanceOf(DomainException.class)
                .hasMessageContaining("Иван Иванов").hasMessageContaining("Петър Петров");
        verify(fx.declarations, never()).save(any());
        verifyNoInteractions(fx.validation, fx.complete);
    }

    @Test
    void jointly_all_valid_registers() {
        Fx fx = twoReps(jointly());
        assertThat(fx.send(IVAN, PETAR).status()).isEqualTo(Status.REGISTERED);
        ArgumentCaptor<Declaration> saved = ArgumentCaptor.forClass(Declaration.class);
        verify(fx.declarations).save(saved.capture());
        assertThat(saved.getValue().signatures()).hasSize(2);
        assertThat(saved.getValue().declarantNationalId()).isEqualTo("ЕГН");
    }

    @Test
    void one_invalid_signature_rejects_whole_submission_naming_signer() {
        Fx fx = twoReps(jointly());
        // печатът на Петър не съвпада с подадения документ
        when(fx.validation.validate(any(), any(), eq("hash-" + PETAR), eq(PETAR)))
                .thenReturn(SignatureValidationResult.invalid(PETAR, Instant.now(), "хешът не съвпада"));
        var o = fx.send(IVAN, PETAR);
        assertThat(o.status()).isEqualTo(Status.REJECTED);
        assertThat(o.failureReason()).hasValueSatisfying(r ->
                assertThat(r).contains("Петър Петров").contains("хешът не съвпада"));
        verify(fx.declarations).save(any());
        verifyNoInteractions(fx.complete, fx.review);
    }

    @Test
    void signer_not_in_record_is_refused() {
        Fx fx = twoReps(severally());
        assertThatThrownBy(() -> fx.send("9999999999")).isInstanceOf(DomainException.class);
        verify(fx.declarations, never()).save(any());
        verifyNoInteractions(fx.validation);
    }

    @Test
    void other_way_goes_to_review() {
        Fx fx = twoReps(new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.OTHER, 2,
                List.of(IVAN, PETAR)));
        assertThat(fx.send(IVAN).status()).isEqualTo(Status.UNDER_REVIEW);
        verify(fx.review).markUnderReview(fx.record.id(), ACTOR);
        verify(fx.notification).sendRaw(any(), any(), any(), eq("Декларация за преглед — начин на представляване"),
                argThat(body -> body.contains("друг начин")), eq(ACTOR));
        verifyNoInteractions(fx.complete);
    }

    @Test
    void authorized_person_goes_to_review_even_if_severally() {
        Fx fx = twoReps(severally());
        var o = fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.of(DOC), List.of(), IVAN);
        assertThat(o.status()).isEqualTo(Status.UNDER_REVIEW);
        verifyNoInteractions(fx.complete);
    }

    @Test
    void validates_each_signature_against_its_signer_not_the_company_eik() {
        Fx fx = twoReps(jointly());
        fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.of(DOC), List.of(), IVAN, PETAR);
        verify(fx.validation).validate(any(), eq(SignatureFormat.PADES), eq("hash-" + IVAN), eq(IVAN));
        verify(fx.validation).validate(any(), eq(SignatureFormat.PADES), eq("hash-" + PETAR), eq(PETAR));
        verify(fx.validation, never()).validate(any(), any(), any(), eq("BG123"));
    }

    // ---- подписани декларации: формат и размер ----

    @Test
    void signed_declaration_must_be_pdf() {
        Fx fx = twoReps(severally());
        var decls = List.of(new SignedDeclaration(IVAN, "GIF89a".getBytes()));
        assertThatThrownBy(() -> fx.service.submit(fx.record.id(), DeclarantCapacity.LEGAL_REPRESENTATIVE, "Име", "ЕГН",
                decls, Optional.empty(), List.of(), ACCOUNT, ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("PDF");
        verify(fx.declarations, never()).save(any());
    }

    @Test
    void signed_declaration_over_10mb_refused() {
        Fx fx = twoReps(severally());
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-".getBytes(), 0, big, 0, 5);
        var decls = List.of(new SignedDeclaration(IVAN, big));
        assertThatThrownBy(() -> fx.service.submit(fx.record.id(), DeclarantCapacity.LEGAL_REPRESENTATIVE, "Име", "ЕГН",
                decls, Optional.empty(), List.of(), ACCOUNT, ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("10 MB");
        verify(fx.declarations, never()).save(any());
    }

    // ---- пълномощно ----

    @Test
    void authorization_document_must_be_a_pdf_up_to_10mb() {
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-".getBytes(), 0, big, 0, 5);
        for (byte[] bad : List.of(new byte[0], "GIF89a".getBytes(), big)) {
            Fx fx = twoReps(severally());
            assertThatThrownBy(() -> fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.of(bad), List.of(), IVAN))
                    .isInstanceOf(DomainException.class).hasMessageContaining("ълномощно");
            verify(fx.declarations, never()).save(any());
        }
    }

    // ---- бележката за начина на представляване ----

    private static SigningInfo otherWay() {
        return new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), RepresentationMode.OTHER, 2, List.of(IVAN, PETAR));
    }

    @Test
    void authorized_person_review_keeps_the_signing_note() {
        Fx fx = twoReps(otherWay());
        var o = fx.submit(DeclarantCapacity.AUTHORIZED_PERSON, Optional.of(DOC), List.of(), IVAN);
        assertThat(o.reviewReason()).hasValueSatisfying(r -> assertThat(r).contains("пълномощното").contains("друг начин"));
        verify(fx.notification).sendRaw(any(), any(), any(), eq("Декларация за преглед — начин на представляване"),
                argThat(body -> body.contains("друг начин")), eq(ACTOR));
    }

    @Test
    void corrections_resubmission_keeps_the_signing_note() {
        RegistryRecord record = legalEntityRecord(List.of(IVAN_P, PETAR_P), RegistrationStatus.CORRECTIONS_REQUESTED);
        Fx fx = new Fx(record).entity(otherWay(), IVAN, PETAR);
        var o = fx.send(IVAN);
        assertThat(o.reviewReason()).hasValueSatisfying(r -> assertThat(r).contains("нередовности").contains("друг начин"));
        verify(fx.notification).sendRaw(any(), any(), any(), eq("Коригирана декларация за преглед"),
                argThat(body -> body.contains("друг начин")), eq(ACTOR));
    }

    // ---- допълнителни документи ----

    private static Attachment pdf() {
        return new Attachment(Optional.of("Протокол"), "%PDF-1.7 x".getBytes());
    }

    private static Outcome sendWith(Fx fx, List<Attachment> attachments) {
        return fx.submit(DeclarantCapacity.LEGAL_REPRESENTATIVE, Optional.empty(), attachments, IVAN);
    }

    @Test
    void more_than_five_attachments_refused() {
        Fx fx = twoReps(severally());
        assertThatThrownBy(() -> sendWith(fx, Collections.nCopies(6, pdf()))).isInstanceOf(DomainException.class);
        verify(fx.declarations, never()).save(any());
    }

    @Test
    void non_pdf_attachment_refused() {
        Fx fx = twoReps(severally());
        assertThatThrownBy(() -> sendWith(fx, List.of(new Attachment(Optional.empty(), "GIF89a".getBytes()))))
                .isInstanceOf(DomainException.class).hasMessageContaining("PDF");
    }

    @Test
    void attachment_over_10mb_refused() {
        Fx fx = twoReps(severally());
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-".getBytes(), 0, big, 0, 5);
        assertThatThrownBy(() -> sendWith(fx, List.of(new Attachment(Optional.empty(), big))))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void attachments_do_not_change_outcome() {
        Fx fx = twoReps(severally());
        assertThat(sendWith(fx, List.of(pdf(), pdf())).status()).isEqualTo(Status.REGISTERED);
        ArgumentCaptor<Declaration> saved = ArgumentCaptor.forClass(Declaration.class);
        verify(fx.declarations).save(saved.capture());
        assertThat(saved.getValue().attachments()).hasSize(2);
    }

    @Test
    void attachments_null_lists_are_treated_as_empty() {
        Fx fx = twoReps(severally());
        var decls = List.of(new SignedDeclaration(IVAN, DOC));
        assertThat(fx.service.submit(fx.record.id(), DeclarantCapacity.LEGAL_REPRESENTATIVE, "Име", "ЕГН", decls,
                Optional.empty(), null, ACCOUNT, ACTOR).status()).isEqualTo(Status.REGISTERED);
        assertThat(fx.service.submit(fx.record.id(), DeclarantCapacity.LEGAL_REPRESENTATIVE, "Име", "ЕГН", decls,
                Optional.empty(), List.of(new Attachment(null, "%PDF-1.7 x".getBytes())), ACCOUNT, ACTOR).status())
                .isEqualTo(Status.REGISTERED);
    }

    // ---- документи за длъжностното лице ----

    @Test
    void lists_documents_of_latest_accepted_submission() {
        Fx fx = twoReps(jointly());
        var docs = List.of(
                new DeclarationRepository.StoredDocument("sig-1", DeclarationRepository.StoredDocument.Kind.DECLARATION, "Иван Иванов"),
                new DeclarationRepository.StoredDocument("sig-2", DeclarationRepository.StoredDocument.Kind.DECLARATION, "Петър Петров"),
                new DeclarationRepository.StoredDocument("auth-1", DeclarationRepository.StoredDocument.Kind.AUTHORIZATION, "Пълномощно"),
                new DeclarationRepository.StoredDocument("att-1", DeclarationRepository.StoredDocument.Kind.ATTACHMENT, "Протокол"));
        when(fx.declarations.listLatestDocuments(fx.record.id())).thenReturn(docs);
        assertThat(fx.service.list(fx.record.id())).containsExactlyElementsOf(docs);
    }

    @Test
    void lists_legacy_single_document() {
        Fx fx = twoReps(jointly());
        var legacy = new DeclarationRepository.StoredDocument("legacy-1",
                DeclarationRepository.StoredDocument.Kind.DECLARATION, "Иван Иванов");
        when(fx.declarations.listLatestDocuments(fx.record.id())).thenReturn(List.of(legacy));
        assertThat(fx.service.list(fx.record.id())).containsExactly(legacy);
    }

    @Test
    void download_refuses_document_of_other_record() {
        Fx fx = twoReps(jointly());
        when(fx.declarations.findDocument(fx.record.id(), "sig-other")).thenReturn(Optional.empty());
        when(fx.declarations.findDocument(fx.record.id(), "sig-1")).thenReturn(Optional.of(DOC));
        assertThat(fx.service.download(fx.record.id(), "sig-other")).isEmpty();
        assertThat(fx.service.download(fx.record.id(), "sig-1")).contains(DOC);
    }

    // ---- данни ----

    private static RegistryRecord legalEntityRecord(List<Person> representatives) {
        return legalEntityRecord(representatives, RegistrationStatus.DRAFT);
    }

    private static RegistryRecord legalEntityRecord(List<Person> representatives, RegistrationStatus status) {
        EntityIdentity identity = new EntityIdentity("BG", "Агенция по вписванията", "BG123", "ACME EOOD");
        Particulars particulars = new LegalEntityParticulars(identity, representatives, "acme@example.bg", "+359888000000", 1);
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.LEGAL_ENTITY,
                particulars, null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                status, null, null, UUID.randomUUID(), null);
    }

    private static RegistryRecord naturalPersonRecord(RegistrationStatus status) {
        Person person = new Person("EGN", IVAN, "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        return RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                status, null, null, UUID.randomUUID(), null);
    }
}
