package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest.Status;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration.SignedDeclaration;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository;
import bg.bulnao.trbg.m02.port.out.RefreshLegalRepresentatives;
import bg.bulnao.trbg.m04.domain.Attendee;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import bg.bulnao.trbg.m08.port.out.QualifiedSignatureValidationPort;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

class DeregistrationRequestServiceTest {

    private static final Actor ACTOR = Actor.AutomatedSystem.TRBG;
    private static final String IVAN = "1234567890";
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final byte[] DOC = "%PDF-1.7 doc".getBytes();

    private final FindRegistryRecord find = mock(FindRegistryRecord.class);
    private final DeregisterRegistryRecord deregister = mock(DeregisterRegistryRecord.class);
    private final FindMeeting findMeeting = mock(FindMeeting.class);
    private final FakeRepository repository = new FakeRepository();
    private final QualifiedSignatureValidationPort validation = mock(QualifiedSignatureValidationPort.class);
    private final AppendJournalEntry journal = mock(AppendJournalEntry.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final DeregistrationRequestService service = new DeregistrationRequestService(find, deregister, findMeeting,
            repository, mock(RefreshLegalRepresentatives.class), validation, mock(LookupRegistrySubject.class),
            mock(ReadNomenclature.class), mock(SealCertificateProvider.class), journal,
            mock(SendNotification.class), transactions, "");

    @Test
    void blocks_when_registered_less_than_six_months_ago_and_shows_earliest_date() {
        RegistryRecord record = registered(Instant.now().minus(30, ChronoUnit.DAYS));
        var overview = service.overview(record.id(), ACCOUNT, IVAN);
        assertThat(overview.eligibility().eligible()).isFalse();
        assertThat(overview.eligibility().earliestDate()).isPresent();
        assertThatThrownBy(() -> service.start(record.id(), ACCOUNT, IVAN, ACTOR)).isInstanceOf(DomainException.class);
    }

    @Test
    void blocks_when_meeting_with_this_number_in_last_six_months() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        Meeting meeting = mock(Meeting.class);
        when(meeting.meetingDate()).thenReturn(LocalDate.now().minusMonths(2));
        when(meeting.attendees()).thenReturn(List.of(new Attendee("Иван", "i@x.bg", Optional.empty(),
                record.registrationNumber().map(RegistrationNumber::value))));
        when(findMeeting.findAll()).thenReturn(List.of(meeting));
        assertThat(service.overview(record.id(), ACCOUNT, IVAN).eligibility().problems())
                .anyMatch(p -> p.contains("среща"));
    }

    @Test
    void self_submission_with_valid_signature_deregisters_immediately() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        when(validation.validate(any(), any(), any(), any())).thenReturn(SignatureValidationResult.valid(IVAN, Instant.now()));

        Status status = service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.SELF,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.empty(), List.of(), ACTOR);

        assertThat(status).isEqualTo(Status.COMPLETED);
        verify(deregister).deregisterByRequest(record.id(), ACTOR);
    }

    @Test
    void authorized_person_goes_to_review_and_official_can_request_corrections_then_approve() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        when(validation.validate(any(), any(), any(), any())).thenReturn(SignatureValidationResult.valid(IVAN, Instant.now()));

        Status status = service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.AUTHORIZED_PERSON,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.of(DOC), List.of(), ACTOR);

        assertThat(status).isEqualTo(Status.UNDER_REVIEW);
        verifyNoInteractions(deregister);
        var item = service.listOpen().get(0);
        assertThat(item.reviewNote()).contains("пълномощно");

        RegistryIdentifier requestId = RegistryIdentifier.of(item.requestId());
        service.requestCorrections(requestId, "Пълномощното не обхваща заличаване.", ACTOR);
        assertThatThrownBy(() -> service.approve(requestId, ACTOR)).isInstanceOf(DomainException.class);

        service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.AUTHORIZED_PERSON,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.of(DOC), List.of(), ACTOR);
        service.approve(requestId, ACTOR);
        verify(deregister).deregisterByRequest(record.id(), ACTOR);
        assertThat(repository.findById(requestId).orElseThrow().status()).isEqualTo(Status.COMPLETED);
    }

    /** Указания само за документ: подписаната декларация и пълномощното се пренасят, без нов подпис. */
    @Test
    void corrections_with_unchanged_data_need_only_the_requested_documents() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        when(validation.validate(any(), any(), any(), any())).thenReturn(SignatureValidationResult.valid(IVAN, Instant.now()));
        service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.AUTHORIZED_PERSON,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.of(DOC), List.of(), ACTOR);
        service.requestCorrections(RegistryIdentifier.of(service.listOpen().get(0).requestId()), "Липсва протокол.", ACTOR);

        assertThatThrownBy(() -> service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.AUTHORIZED_PERSON,
                List.of(), Optional.empty(), List.of(), ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("поне един документ");

        var attachment = new bg.bulnao.trbg.m02.port.in.SubmitDeclaration.Attachment(Optional.of("Протокол"), DOC);
        assertThat(service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.AUTHORIZED_PERSON,
                List.of(), Optional.empty(), List.of(attachment), ACTOR)).isEqualTo(Status.UNDER_REVIEW);
        assertThat(repository.submitted).extracting(d -> d.kind().name())
                .containsExactlyInAnyOrder("SIGNED_DECLARATION", "AUTHORIZATION", "ATTACHMENT");
    }

    @Test
    void validates_and_stores_the_signed_revision_not_the_uploaded_file() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        byte[] revision = {7};
        when(validation.signedRevision(DOC)).thenReturn(revision);
        when(validation.validate(same(revision), any(), any(), any())).thenReturn(SignatureValidationResult.valid(IVAN, Instant.now()));

        service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.SELF,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.empty(), List.of(), ACTOR);

        assertThat(repository.submitted.get(0).content()).isEqualTo(revision);
    }

    @Test
    void signature_check_runs_outside_the_transaction_and_a_withdrawal_during_it_wins() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        clearInvocations(transactions);
        when(validation.validate(any(), any(), any(), any())).thenAnswer(i -> {
            verifyNoInteractions(transactions);
            service.withdraw(record.id(), ACCOUNT, IVAN, ACTOR);
            return SignatureValidationResult.valid(IVAN, Instant.now());
        });

        assertThatThrownBy(() -> service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.SELF,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.empty(), List.of(), ACTOR))
                .isInstanceOf(DomainException.class);
        assertThat(repository.findLatestByRecord(record.id()).orElseThrow().status()).isEqualTo(Status.WITHDRAWN);
        verifyNoInteractions(deregister);
    }

    @Test
    void invalid_signature_is_rejected_without_state_change() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        service.start(record.id(), ACCOUNT, IVAN, ACTOR);
        sealFor(record);
        when(validation.validate(any(), any(), any(), any())).thenReturn(SignatureValidationResult.invalid(IVAN, Instant.now(), "подправен"));

        assertThatThrownBy(() -> service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.SELF,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.empty(), List.of(), ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("подправен");
        assertThat(repository.findLatestByRecord(record.id()).orElseThrow().status()).isEqualTo(Status.DRAFT);
    }

    @Test
    void corrections_cannot_be_signed_or_submitted_after_the_deadline() {
        RegistryRecord record = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        Instant longAgo = Instant.now().minus(12, ChronoUnit.DAYS);
        repository.save(DeregistrationRequest.restore(RegistryIdentifier.generate(), record.id(), longAgo,
                Status.CORRECTIONS_REQUESTED, longAgo, DeclarantCapacity.SELF, null, "указания", null));
        sealFor(record);

        assertThatThrownBy(() -> service.preview(record.id(), ACCOUNT, IVAN, IVAN))
                .isInstanceOf(DomainException.class).hasMessageContaining("изтече");
        assertThatThrownBy(() -> service.submit(record.id(), ACCOUNT, IVAN, DeclarantCapacity.SELF,
                List.of(new SignedDeclaration(IVAN, DOC)), Optional.empty(), List.of(), ACTOR))
                .isInstanceOf(DomainException.class).hasMessageContaining("изтече");
        verifyNoInteractions(validation, deregister);
    }

    /** Указания в сряда: 7-ият ден е следващата сряда, до края ѝ. */
    @Test
    void deadline_is_the_end_of_the_seventh_day() {
        Instant given = Instant.parse("2026-12-02T08:00:00Z");
        var request = DeregistrationRequest.restore(RegistryIdentifier.generate(), RegistryIdentifier.generate(), given,
                Status.CORRECTIONS_REQUESTED, given, DeclarantCapacity.SELF, null, "указания", null);
        assertThat(request.deadline()).isEqualTo(Instant.parse("2026-12-09T21:59:59.999999Z"));
    }

    @Test
    void one_failing_request_does_not_stop_the_nightly_expiry() {
        Instant longAgo = Instant.now().minus(12, ChronoUnit.DAYS);
        RegistryRecord broken = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        RegistryRecord ok = registered(Instant.now().minus(400, ChronoUnit.DAYS));
        for (RegistryRecord record : List.of(broken, ok)) {
            repository.save(DeregistrationRequest.restore(RegistryIdentifier.generate(), record.id(), longAgo,
                    Status.CORRECTIONS_REQUESTED, longAgo, DeclarantCapacity.SELF, null, "указания", null));
        }
        doThrow(new IllegalStateException("повреден запис")).when(journal).lockChain(broken.id());

        assertThat(service.enforceDeadlines(ACTOR, false).expired()).isEqualTo(1);
        assertThat(repository.findLatestByRecord(ok.id()).orElseThrow().status()).isEqualTo(Status.EXPIRED);
    }

    private void sealFor(RegistryRecord record) {
        DeregistrationRequest request = repository.findLatestByRecord(record.id()).orElseThrow();
        repository.saveSeal(request.id(), IVAN, "hash", new byte[]{1});
        when(validation.signedRevision(any())).thenAnswer(i -> i.getArgument(0));
    }

    private RegistryRecord registered(Instant registeredAt) {
        Person person = new Person("EGN", IVAN, "Иван", Optional.empty(), "Иванов");
        Particulars particulars = new NaturalPersonParticulars(person, "ivan@example.bg", "+359888000000", Optional.empty());
        RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(), EntryType.NATURAL_PERSON,
                particulars, null, List.of("09"), List.of("1400"),
                List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
                RegistrationStatus.REGISTERED, RegistrationNumber.generate(2026, "0500", 1, 1), null,
                ACCOUNT, null).withLifecycle(registeredAt, null, null);
        when(find.findById(record.id())).thenReturn(Optional.of(record));
        when(find.findByDeclarant(any())).thenReturn(List.of(record));
        return record;
    }

    /** In-memory заместител на V57 таблиците. */
    private static final class FakeRepository implements DeregistrationRequestRepository {
        List<NewDocument> submitted = List.of();
        Instant submittedAt;
        private final Map<RegistryIdentifier, DeregistrationRequest> requests = new LinkedHashMap<>();
        private final Map<String, SealedPdf> seals = new HashMap<>();

        public void save(DeregistrationRequest r) { requests.put(r.id(), r); }
        public Optional<DeregistrationRequest> findById(RegistryIdentifier id) { return Optional.ofNullable(requests.get(id)); }
        public Optional<RegistryIdentifier> findRecordId(RegistryIdentifier id) {
            return findById(id).map(DeregistrationRequest::registryRecordId);
        }
        public Optional<DeregistrationRequest> findLatestByRecord(RegistryIdentifier recordId) {
            return requests.values().stream().filter(r -> r.registryRecordId().equals(recordId))
                    .reduce((a, b) -> b);
        }
        public List<DeregistrationRequest> findByStatus(DeregistrationRequest.Status status) {
            return requests.values().stream().filter(r -> r.status() == status).toList();
        }
        public Optional<SealedPdf> findSeal(RegistryIdentifier requestId, String signer) {
            return Optional.ofNullable(seals.get(requestId + "/" + signer));
        }
        public void saveSeal(RegistryIdentifier requestId, String signer, String sha256, byte[] pdf) {
            seals.put(requestId + "/" + signer, new SealedPdf(sha256, pdf, Instant.now()));
        }
        public void replaceSubmittedDocuments(RegistryIdentifier requestId, List<NewDocument> documents) {
            submitted = documents;
            submittedAt = Instant.now();
        }
        public List<Document> listSubmittedDocuments(RegistryIdentifier requestId) {
            return java.util.stream.IntStream.range(0, submitted.size()).mapToObj(i -> {
                NewDocument d = submitted.get(i);
                return new Document(String.valueOf(i), d.kind(), d.signerIdentifier(), d.label(), d.sha256(),
                        d.signatureValid(), d.failureReason(), submittedAt);
            }).toList();
        }
        public Optional<byte[]> downloadDocument(RegistryIdentifier requestId, String documentId) {
            return Optional.of(submitted.get(Integer.parseInt(documentId)).content());
        }
    }
}
