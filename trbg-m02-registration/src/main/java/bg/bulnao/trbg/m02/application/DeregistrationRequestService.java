package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.IdentityKey;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.DeregisterRegistryRecord;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest;
import bg.bulnao.trbg.m02.domain.DeregistrationRequest.Status;
import bg.bulnao.trbg.m02.domain.event.DeregistrationRequestChanged;
import bg.bulnao.trbg.m02.port.in.ManageDeregistrationRequest;
import bg.bulnao.trbg.m02.port.in.ReviewDeregistrationRequests;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository.DocumentKind;
import bg.bulnao.trbg.m02.port.out.DeregistrationRequestRepository.NewDocument;
import bg.bulnao.trbg.m02.port.out.RefreshLegalRepresentatives;
import bg.bulnao.trbg.m04.domain.Meeting;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import bg.bulnao.trbg.m08.port.out.QualifiedSignatureValidationPort;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Заявление за заличаване на вписването по чл. 16, ал. 1 ЗППИ / чл. 8, ал. 1 от Наредбата —
 * договореният поток е в docs/deregistration.md. Преизползва механизма на вписването:
 * запечатан PDF за всеки подписващ, КЕП/PAdES проверка, {@link SigningRequirement} за ЮЛ.
 *
 * <p>П1: партидата е вписана и няма друго незавършено заявление. П2: вписана преди поне
 * 6 месеца и няма среща в М04 с номера ѝ през последните 6 месеца. Проверяват се при
 * започване, при подписване (печат) и повторно при подаване.
 *
 * <p>Към длъжностно лице отива по правилата на вписването (упълномощено лице, начин на
 * представляване по ТР, повторно подаване след указания); иначе — незабавно заличаване.
 */
@Service
public class DeregistrationRequestService implements ManageDeregistrationRequest, ReviewDeregistrationRequests {

    private static final Logger log = LoggerFactory.getLogger(DeregistrationRequestService.class);
    private static final ZoneId SOFIA = ZoneId.of("Europe/Sofia");
    private static final int INACTIVITY_MONTHS = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DEADLINE_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy 'г.,' HH:mm 'ч.'").withZone(SOFIA);
    private static final Duration REMINDER_FROM = Duration.ofDays(1);
    private static final Duration REMINDER_UNTIL = Duration.ofDays(2);

    private final FindRegistryRecord findRegistryRecord;
    private final DeregisterRegistryRecord deregisterRegistryRecord;
    private final FindMeeting findMeeting;
    private final DeregistrationRequestRepository repository;
    private final RefreshLegalRepresentatives refreshLegalRepresentatives;
    private final QualifiedSignatureValidationPort signatureValidationPort;
    private final LookupRegistrySubject lookupRegistrySubject;
    private final ReadNomenclature readNomenclature;
    private final SealCertificateProvider certificateProvider;
    private final AppendJournalEntry journal;
    private final SendNotification sendNotification;
    private final TransactionTemplate tx;
    private final String escalationTo;

    public DeregistrationRequestService(FindRegistryRecord findRegistryRecord,
                                        DeregisterRegistryRecord deregisterRegistryRecord, FindMeeting findMeeting,
                                        DeregistrationRequestRepository repository,
                                        RefreshLegalRepresentatives refreshLegalRepresentatives,
                                        QualifiedSignatureValidationPort signatureValidationPort,
                                        LookupRegistrySubject lookupRegistrySubject, ReadNomenclature readNomenclature,
                                        SealCertificateProvider certificateProvider, AppendJournalEntry journal,
                                        SendNotification sendNotification, PlatformTransactionManager transactionManager,
                                        @Value("${trbg.review.escalation-to:}") String escalationTo) {
        this.findRegistryRecord = findRegistryRecord;
        this.deregisterRegistryRecord = deregisterRegistryRecord;
        this.findMeeting = findMeeting;
        this.repository = repository;
        this.refreshLegalRepresentatives = refreshLegalRepresentatives;
        this.signatureValidationPort = signatureValidationPort;
        this.lookupRegistrySubject = lookupRegistrySubject;
        this.readNomenclature = readNomenclature;
        this.certificateProvider = certificateProvider;
        this.journal = journal;
        this.sendNotification = sendNotification;
        this.tx = new TransactionTemplate(transactionManager);
        this.escalationTo = escalationTo == null ? "" : escalationTo.trim();
    }

    // ---------------------------------------------------------------- самообслужване

    @Override
    @Transactional(readOnly = true)
    public Overview overview(RegistryIdentifier recordId, UUID accountId, String personIdentifier) {
        return overviewOf(accessible(recordId, accountId, personIdentifier));
    }

    /** Без обща транзакция: актуализацията от ТР и журналът на справките в RegiX се записват
     * независимо дали започването после откаже (напр. лицето вече не е представител). */
    @Override
    public Overview start(RegistryIdentifier recordId, UUID accountId, String personIdentifier, Actor actor) {
        RegistryRecord record = accessible(recordId, accountId, personIdentifier);
        Optional<DeregistrationRequest> open = openRequest(recordId);
        if (open.isPresent() && open.get().status() == Status.DRAFT) {
            return overviewOf(record);
        }
        requireEligible(record, open);
        if (record.particulars() instanceof LegalEntityParticulars) {
            refreshLegalRepresentatives.refresh(recordId, actor);
            record = accessible(recordId, accountId, personIdentifier); // представителите може да са сменени
            requireEligible(record, Optional.empty());
        }
        RegistryRecord checked = record;
        return tx.execute(status -> {
            DeregistrationRequest request = DeregistrationRequest.start(recordId);
            repository.save(request);
            journalChange(request, actor, "DeregistrationRequestStarted", Map.of("registryRecordId", recordId.toString()));
            return overviewOf(checked);
        });
    }

    @Override
    public byte[] preview(RegistryIdentifier recordId, UUID accountId, String personIdentifier, String signerIdentifier) {
        RegistryRecord record = accessible(recordId, accountId, personIdentifier);
        DeregistrationRequest request = signableRequest(recordId);
        requireEligible(record, Optional.empty());
        Person signer = DeclarationPreviewService.signers(record).stream()
                .filter(p -> p.identifier().equals(signerIdentifier)).findFirst()
                .orElseThrow(() -> new DomainException("Няма такъв подписващ по партидата."));
        // ponytail: глобален lock за find→печат→запис (иначе два паралелни печата за един подписващ);
        // заявленията са рядко събитие — ключ по (заявление, подписващ), ако някога стане тясно място.
        synchronized (this) {
            return tx.execute(status -> repository.findSeal(request.id(), signer.identifier())
                    .filter(s -> !stale(s, record))
                    .map(DeregistrationRequestRepository.SealedPdf::pdf)
                    .orElseGet(() -> seal(record, request, signer)));
        }
    }

    /** Печат отпреди последната промяна на партидата не отразява текущите данни. */
    private static boolean stale(DeregistrationRequestRepository.SealedPdf seal, RegistryRecord record) {
        return record.lastModifiedAt() != null && seal.createdAt().isBefore(record.lastModifiedAt());
    }

    private byte[] seal(RegistryRecord record, DeregistrationRequest request, Person signer) {
        byte[] unsigned = DeclarationPdfRenderer.renderDeregistration(record, new NomenclatureLookup(readNomenclature), signer);
        DeclarationPdfSigner.SealedPdf sealed = new DeclarationPdfSigner(certificateProvider).seal(unsigned);
        repository.saveSeal(request.id(), signer.identifier(), sealed.sha256Hash(), sealed.bytes());
        journalChange(request, Actor.AutomatedSystem.TRBG, "DeregistrationDeclarationSealed",
                Map.of("signerIdentifier", signer.identifier(), "hash", sealed.sha256Hash()));
        return sealed.bytes();
    }

    /** Без обща транзакция по същата причина като {@link DeclarationService#submit}: проверката на подписите
     * и справката в ТР са мрежови извиквания. Записът е накрая, само ако нищо не е променено междувременно. */
    @Override
    public Status submit(RegistryIdentifier recordId, UUID accountId, String personIdentifier, DeclarantCapacity capacity,
                         List<SubmitDeclaration.SignedDeclaration> declarations, Optional<byte[]> authorizationDocument,
                         List<SubmitDeclaration.Attachment> attachments, Actor actor) {
        RegistryRecord record = accessible(recordId, accountId, personIdentifier);
        DeregistrationRequest request = signableRequest(recordId);
        boolean resubmission = request.status() == Status.CORRECTIONS_REQUESTED;
        requireEligible(record, Optional.empty());

        // Както при вписването (DeclarationService#submit): при непроменени данни вече подписаното важи.
        List<DeregistrationRequestRepository.Document> previous = resubmission
                ? repository.listSubmittedDocuments(request.id()) : List.of();
        boolean stillValid = !previous.isEmpty() && (record.lastModifiedAt() == null || previous.stream()
                .noneMatch(d -> d.createdAt().isBefore(record.lastModifiedAt())));
        DeclarationService.requireFiles(declarations.isEmpty(), authorizationDocument.isPresent()
                || (attachments != null && !attachments.isEmpty()), resubmission, stillValid);
        List<Person> signers = DeclarationPreviewService.signers(record);
        Set<String> signedIds = new HashSet<>();
        List<NewDocument> documents = new ArrayList<>();
        String firstFailure = null;
        for (SubmitDeclaration.SignedDeclaration d : declarations) {
            DeclarationService.requirePdf(d.document(), "Подписаната декларация трябва да е във формат PDF.",
                    "Подписана декларация надвишава 10 MB.");
            if (!signedIds.add(d.signerIdentifier())) {
                throw new DomainException("Повече от една декларация за един и същ подписващ: " + d.signerIdentifier() + ".");
            }
            Person signer = signers.stream().filter(p -> p.identifier().equals(d.signerIdentifier())).findFirst()
                    .orElseThrow(() -> new DomainException("Лицето " + d.signerIdentifier() + " не е подписващ по тази партида."));
            var seal = repository.findSeal(request.id(), signer.identifier())
                    .orElseThrow(() -> new DomainException(
                            "Свалете декларацията за " + signer.fullName() + " отново — липсва запечатан образец."));
            if (stale(seal, record)) {
                throw new DomainException("Данните по партидата са променени след свалянето на декларацията за "
                        + signer.fullName() + " — свалете я отново и я подпишете.");
            }
            byte[] document = signatureValidationPort.signedRevision(d.document());
            SignatureValidationResult result = signatureValidationPort.validate(
                    document, SignatureFormat.PADES, seal.sha256(), signer.identifier());
            if (!result.valid() && firstFailure == null) {
                firstFailure = "Декларацията на " + signer.fullName() + ": "
                        + result.failureReasonOptional().orElse("невалиден подпис");
            }
            documents.add(new NewDocument(DocumentKind.SIGNED_DECLARATION, signer.identifier(),
                    "Декларация — " + signer.fullName(), sha256(document), document, result.valid(),
                    result.failureReasonOptional().orElse(null)));
        }
        if (firstFailure != null) {
            throw new DomainException(firstFailure);
        }
        DeclarationService.validateAttachments(attachments);
        for (DeregistrationRequestRepository.Document d : previous) {
            boolean keep = switch (d.kind()) {
                case SIGNED_DECLARATION -> stillValid && signedIds.add(d.signerIdentifier());
                case AUTHORIZATION -> stillValid && authorizationDocument.isEmpty();
                case ATTACHMENT -> true;
                case SEAL -> false;
            };
            if (keep) {
                documents.add(new NewDocument(d.kind(), d.signerIdentifier(), d.label(), d.sha256(),
                        repository.downloadDocument(request.id(), d.id()).orElseThrow(), d.signatureValid(), d.failureReason()));
            }
        }

        Optional<String> reviewNote = Optional.empty();
        if (record.particulars() instanceof LegalEntityParticulars lp) {
            SigningRequirement.Result r = SigningRequirement.evaluate(signingInfo(record, lp, accountId, actor),
                    lp.representatives(), signedIds);
            if (r.verdict() == SigningRequirement.Verdict.NOT_SATISFIED) {
                throw new DomainException(r.note().orElse("Недостатъчни подписи."));
            }
            if (r.verdict() == SigningRequirement.Verdict.REVIEW) {
                reviewNote = r.note();
            }
        }
        if (capacity == DeclarantCapacity.AUTHORIZED_PERSON) {
            if (authorizationDocument.isPresent()) {
                byte[] authorization = authorizationDocument.get();
                DeclarationService.requirePdf(authorization, "Пълномощното трябва да е във формат PDF.",
                        "Пълномощното надвишава 10 MB.");
                documents.add(new NewDocument(DocumentKind.AUTHORIZATION, null, "Пълномощно", sha256(authorization),
                        authorization, null, null));
            } else if (documents.stream().noneMatch(d -> d.kind() == DocumentKind.AUTHORIZATION)) {
                throw new DomainException(
                        "Не сте самото лице/законен представител — прикачете пълномощно, което изрично обхваща заличаване.");
            }
            String note = "Подадено от упълномощено лице — проверете дали пълномощното изрично обхваща заличаване.";
            reviewNote = Optional.of(reviewNote.map(n -> n + "; " + note).orElse(note));
        }
        for (SubmitDeclaration.Attachment a : attachments == null ? List.<SubmitDeclaration.Attachment>of() : attachments) {
            documents.add(new NewDocument(DocumentKind.ATTACHMENT, null, a.description().orElse("Допълнителен документ"),
                    sha256(a.document()), a.document(), null, null));
        }
        if (resubmission) {
            reviewNote = Optional.of("Повторно подаване след указания" + reviewNote.map(n -> " — " + n).orElse("") + ".");
        }

        Optional<String> note = reviewNote;
        return tx.execute(status -> {
            journal.lockChain(recordId); // преди прочитането — виж lockRecordOf
            DeclarationService.requireUnchanged(record, findRegistryRecord.findById(recordId));
            DeregistrationRequest current = signableRequest(recordId);
            if (!current.id().equals(request.id()) || current.status() != request.status()
                    || !current.statusSince().equals(request.statusSince())) {
                throw new DomainException("Заявлението е променено, докато подаването се обработваше — "
                        + "презаредете страницата и проверете състоянието му.");
            }
            return store(record, current, capacity, documents, signedIds, note, actor);
        });
    }

    private Status store(RegistryRecord record, DeregistrationRequest request, DeclarantCapacity capacity,
                         List<NewDocument> documents, Set<String> signedIds, Optional<String> reviewNote, Actor actor) {
        repository.replaceSubmittedDocuments(request.id(), documents);
        request.submitted(capacity);
        journalChange(request, actor, "DeregistrationRequestSubmitted", Map.of("capacity", capacity.name(),
                "signers", String.join(",", signedIds), "attachments", String.valueOf(documents.size() - signedIds.size())));

        if (reviewNote.isPresent()) {
            request.toReview(reviewNote.get());
            repository.save(request);
            journalChange(request, actor, "DeregistrationRequestUnderReview", Map.of("note", reviewNote.get()));
            notifyRecord(record, "DEREGISTRATION_REQUEST_UNDER_REVIEW", Map.of(), actor);
            sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRole(Actor.Role.AUDIT_OFFICE_OFFICIAL)),
                    NotificationChannel.INTERNAL_INBOX, Optional.empty(), "Заявление за заличаване очаква преглед",
                    "Заявление за заличаване по партида " + number(record) + " очаква преглед в работния списък.", actor);
            return Status.UNDER_REVIEW;
        }
        deregisterRegistryRecord.deregisterByRequest(record.id(), actor);
        request.complete();
        repository.save(request);
        journalChange(request, actor, "DeregistrationRequestCompleted", Map.of());
        return Status.COMPLETED;
    }

    @Override
    @Transactional
    public void withdraw(RegistryIdentifier recordId, UUID accountId, String personIdentifier, Actor actor) {
        journal.lockChain(recordId);
        accessible(recordId, accountId, personIdentifier);
        DeregistrationRequest request = openRequest(recordId)
                .orElseThrow(() -> new DomainException("Няма незавършено заявление за заличаване."));
        request.withdraw();
        repository.save(request);
        journalChange(request, actor, "DeregistrationRequestWithdrawn", Map.of());
    }

    // ---------------------------------------------------------------- длъжностно лице (М03)

    @Override
    @Transactional(readOnly = true)
    public List<QueueItem> listOpen() {
        Instant now = Instant.now();
        List<QueueItem> items = new ArrayList<>();
        for (Status status : List.of(Status.UNDER_REVIEW, Status.CORRECTIONS_REQUESTED)) {
            for (DeregistrationRequest r : repository.findByStatus(status)) {
                RegistryRecord record = findRegistryRecord.findById(r.registryRecordId()).orElse(null);
                items.add(new QueueItem(r.id().toString(), r.registryRecordId().toString(),
                        record == null ? null : number(record),
                        record == null ? null : record.particulars().displayName(),
                        r.status(), r.statusSince(), r.deadline(), now.isAfter(r.deadline()),
                        r.capacity().map(Enum::name).orElse(null), r.reviewNote().orElse(null)));
            }
        }
        items.sort(Comparator.comparing(QueueItem::statusSince));
        return items;
    }

    @Override
    @Transactional
    public void approve(RegistryIdentifier requestId, Actor actor) {
        lockRecordOf(requestId);
        DeregistrationRequest request = loadRequest(requestId);
        if (request.status() != Status.UNDER_REVIEW) {
            throw new DomainException("Заявлението не е в процес на проверка.");
        }
        RegistryRecord record = loadRecord(request.registryRecordId());
        // Партида, заличена междувременно служебно, не се заличава втори път — само се приключва заявлението.
        if (record.status() == RegistrationStatus.REGISTERED) {
            deregisterRegistryRecord.deregisterByRequest(record.id(), actor);
        }
        request.complete();
        repository.save(request);
        journalChange(request, actor, "DeregistrationRequestCompleted", Map.of());
    }

    @Override
    @Transactional
    public void requestCorrections(RegistryIdentifier requestId, String instructions, Actor actor) {
        lockRecordOf(requestId);
        DeregistrationRequest request = loadRequest(requestId);
        request.requestCorrections(instructions);
        repository.save(request);
        journalChange(request, actor, "DeregistrationCorrectionsRequested", Map.of("instructions", instructions));
        notifyRecord(loadRecord(request.registryRecordId()), "DEREGISTRATION_CORRECTIONS_REQUESTED",
                Map.of("instructions", instructions, "deadline", DEADLINE_FORMAT.format(request.deadline())), actor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeregistrationRequestRepository.Document> documents(RegistryIdentifier requestId) {
        return repository.listSubmittedDocuments(requestId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> download(RegistryIdentifier requestId, String documentId) {
        return repository.downloadDocument(requestId, documentId);
    }

    /** Всяко заявление е в собствена транзакция — грешка при едно не връща назад и не спира останалите. */
    @Override
    public DeadlineResult enforceDeadlines(Actor actor, boolean sendReminders) {
        Instant now = Instant.now();
        closeWhereRecordDeregisteredElsewhere(actor);
        int expired = 0;
        int reminded = 0;
        for (DeregistrationRequest listed : repository.findByStatus(Status.CORRECTIONS_REQUESTED)) {
            switch (locked(listed, r -> expireOrRemind(r, now, sendReminders, actor)).orElse(Outcome.NONE)) {
                case EXPIRED -> expired++;
                case REMINDED -> reminded++;
                default -> { }
            }
        }
        int escalated = 0;
        for (DeregistrationRequest listed : repository.findByStatus(Status.UNDER_REVIEW)) {
            if (locked(listed, r -> escalateIfOverdue(r, now, actor)).orElse(Outcome.NONE) == Outcome.ESCALATED) {
                escalated++;
            }
        }
        return new DeadlineResult(expired, reminded, escalated);
    }

    private enum Outcome { NONE, EXPIRED, REMINDED, ESCALATED }

    private Outcome expireOrRemind(DeregistrationRequest r, Instant now, boolean sendReminders, Actor actor) {
        if (r.status() != Status.CORRECTIONS_REQUESTED) {
            return Outcome.NONE;
        }
        RegistryRecord record = findRegistryRecord.findById(r.registryRecordId()).orElse(null);
        Duration remaining = Duration.between(now, r.deadline());
        if (remaining.isNegative()) {
            r.expire();
            repository.save(r);
            journalChange(r, actor, "DeregistrationRequestExpired", Map.of());
            if (record != null) {
                notifyRecord(record, "DEREGISTRATION_REQUEST_EXPIRED", Map.of(), actor);
            }
            return Outcome.EXPIRED;
        }
        if (sendReminders && record != null && remaining.compareTo(REMINDER_FROM) > 0 && remaining.compareTo(REMINDER_UNTIL) <= 0) {
            notifyRecord(record, "DEREGISTRATION_CORRECTIONS_DEADLINE_REMINDER",
                    Map.of("deadline", DEADLINE_FORMAT.format(r.deadline())), actor);
            return Outcome.REMINDED;
        }
        return Outcome.NONE;
    }

    private Outcome escalateIfOverdue(DeregistrationRequest r, Instant now, Actor actor) {
        if (r.status() != Status.UNDER_REVIEW || !now.isAfter(r.deadline()) || r.escalatedAt().isPresent()) {
            return Outcome.NONE;
        }
        r.escalated();
        repository.save(r);
        escalate(r, actor);
        return Outcome.ESCALATED;
    }

    /** Партида, заличена по друг ред (служебно, при равнение) — заявлението се приключва без писма. */
    private void closeWhereRecordDeregisteredElsewhere(Actor actor) {
        for (Status status : Status.OPEN) {
            for (DeregistrationRequest listed : repository.findByStatus(status)) {
                locked(listed, r -> {
                    boolean registered = findRegistryRecord.findById(r.registryRecordId())
                            .map(rec -> rec.status() == RegistrationStatus.REGISTERED).orElse(false);
                    if (r.isOpen() && !registered) {
                        r.complete();
                        repository.save(r);
                        journalChange(r, actor, "DeregistrationRequestClosed",
                                Map.of("reason", "Партидата вече не е вписана (заличена по друг ред)."));
                    }
                    return Outcome.NONE;
                });
            }
        }
    }

    /** Нова транзакция за едно заявление: заключване на партидата и повторно прочитане.
     * @return празно — заявлението го няма или обработката му е пропаднала (записана в лога). */
    private <T> Optional<T> locked(DeregistrationRequest listed, Function<DeregistrationRequest, T> action) {
        try {
            return tx.execute(status -> {
                journal.lockChain(listed.registryRecordId());
                return repository.findById(listed.id()).map(action);
            });
        } catch (RuntimeException e) {
            log.error("Заявление за заличаване {} не е обработено по срокове.", listed.id(), e);
            return Optional.empty();
        }
    }

    private void escalate(DeregistrationRequest r, Actor actor) {
        RegistryRecord record = findRegistryRecord.findById(r.registryRecordId()).orElse(null);
        Map<String, String> params = Map.of(
                "name", record == null ? "" : Objects.toString(record.particulars().displayName(), ""),
                "registrationNumber", record == null ? "" : number(record),
                "deadline", DEADLINE_FORMAT.format(r.deadline()));
        Optional<NotificationTarget> admins = Optional.of(new NotificationTarget.ForRole(Actor.Role.ADMINISTRATOR));
        sendNotification.sendUsingTemplate(admins, NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                "DEREGISTRATION_REVIEW_OVERDUE", params, actor);
        if (!escalationTo.isEmpty()) {
            sendNotification.sendUsingTemplate(admins, NotificationChannel.EMAIL, Optional.of(escalationTo),
                    "DEREGISTRATION_REVIEW_OVERDUE", params, actor);
        }
    }

    // ---------------------------------------------------------------- проверки

    private Overview overviewOf(RegistryRecord record) {
        Optional<DeregistrationRequest> latest = repository.findLatestByRecord(record.id());
        Optional<DeregistrationRequest> open = latest.filter(DeregistrationRequest::isOpen);
        Optional<RequestView> view = latest.map(r -> new RequestView(r.id().toString(), r.status(), r.statusSince(),
                r.status() == Status.UNDER_REVIEW || r.status() == Status.CORRECTIONS_REQUESTED
                        ? Optional.of(r.deadline()) : Optional.empty(),
                r.status() == Status.CORRECTIONS_REQUESTED ? r.instructions() : Optional.empty()));
        List<Signer> signers = DeclarationPreviewService.signers(record).stream()
                .map(p -> new Signer(p.identifier(), p.identifierType(), p.fullName())).toList();
        List<String> otherActive = findRegistryRecord.findByDeclarant(IdentityKey.of(record.particulars())).stream()
                .filter(r -> !r.id().equals(record.id()) && r.status() == RegistrationStatus.REGISTERED)
                .map(DeregistrationRequestService::number).toList();
        return new Overview(eligibility(record, open), view, signers, otherActive);
    }

    private void requireEligible(RegistryRecord record, Optional<DeregistrationRequest> open) {
        Eligibility e = eligibility(record, open);
        if (!e.eligible()) {
            throw new DomainException(String.join(" ", e.problems()));
        }
    }

    /** П1 + П2 (docs/deregistration.md). */
    Eligibility eligibility(RegistryRecord record, Optional<DeregistrationRequest> open) {
        List<String> problems = new ArrayList<>();
        if (record.status() != RegistrationStatus.REGISTERED) {
            problems.add("Заличаване по заявление може да се заяви само за вписана партида.");
        }
        if (open.isPresent() && open.get().status() != Status.DRAFT) {
            problems.add("По партидата има незавършено заявление за заличаване — изчакайте решението или го оттеглете.");
        }
        LocalDate today = LocalDate.now(SOFIA);
        LocalDate earliest = null;
        Optional<LocalDate> registeredOn = record.registeredAt().map(i -> i.atZone(SOFIA).toLocalDate());
        if (registeredOn.isPresent() && today.isBefore(registeredOn.get().plusMonths(INACTIVITY_MONTHS))) {
            earliest = registeredOn.get().plusMonths(INACTIVITY_MONTHS);
            problems.add("Партидата е вписана на " + DATE.format(registeredOn.get()) + " — заличаване по заявление е "
                    + "възможно, когато в продължение на поне 6 месеца не са налице предпоставките по чл. 13, ал. 1 ЗППИ.");
        }
        Optional<LocalDate> lastMeeting = lastMeetingDate(record);
        if (lastMeeting.isPresent() && today.isBefore(lastMeeting.get().plusMonths(INACTIVITY_MONTHS))) {
            LocalDate fromMeeting = lastMeeting.get().plusMonths(INACTIVITY_MONTHS);
            earliest = earliest == null || fromMeeting.isAfter(earliest) ? fromMeeting : earliest;
            problems.add("В регистъра има среща с Ваше участие от " + DATE.format(lastMeeting.get())
                    + " — изминали са по-малко от 6 месеца.");
        }
        if (earliest != null) {
            problems.add("Най-ранната дата за заявяване е " + DATE.format(earliest) + ".");
        }
        return new Eligibility(problems.isEmpty(), problems, Optional.ofNullable(earliest));
    }

    /** ponytail: пълно обхождане на срещите в паметта (attendees са JSON); при ръст — индекс/колона за номера. */
    private Optional<LocalDate> lastMeetingDate(RegistryRecord record) {
        Optional<String> number = record.registrationNumber().map(RegistrationNumber::value);
        if (number.isEmpty()) {
            return Optional.empty();
        }
        return findMeeting.findAll().stream()
                .filter(m -> m.attendees().stream().anyMatch(a -> a.registrationNumber().equals(number)))
                .map(Meeting::meetingDate)
                .max(Comparator.naturalOrder());
    }

    private SigningInfo signingInfo(RegistryRecord record, LegalEntityParticulars lp, UUID accountId, Actor actor) {
        if (!"BG".equalsIgnoreCase(lp.identity().registrationCountry())) {
            return SigningInfo.UNKNOWN;
        }
        LookupContext ctx = LookupContext.registration(record.id(), record.id().asUuid().toString(),
                accountId.toString());
        return lookupRegistrySubject.checkEntityAlive(lp.identity().identifier(), ctx, actor).signing();
    }

    // ---------------------------------------------------------------- помощни

    private RegistryRecord accessible(RegistryIdentifier id, UUID accountId, String personIdentifier) {
        RegistryRecord record = loadRecord(id);
        if (!record.isAccessibleBy(accountId, personIdentifier)) {
            throw new DomainException("Нямате права върху тази партида.");
        }
        return record;
    }

    private RegistryRecord loadRecord(RegistryIdentifier id) {
        return findRegistryRecord.findById(id)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
    }

    /** Подаване, оттегляне, решение и нощна задача по една партида се редят едно след друго (заключване
     * до края на транзакцията) и всяко чете заявлението СЛЕД него. Затова тук се чете само номерът на
     * партидата — зареденото преди заключването заявление би останало старо до края на транзакцията. */
    private void lockRecordOf(RegistryIdentifier requestId) {
        repository.findRecordId(requestId).ifPresent(journal::lockChain);
    }

    private DeregistrationRequest loadRequest(RegistryIdentifier id) {
        return repository.findById(id).orElseThrow(() -> new DomainException("Няма заявление за заличаване " + id));
    }

    private Optional<DeregistrationRequest> openRequest(RegistryIdentifier recordId) {
        return repository.findLatestByRecord(recordId).filter(DeregistrationRequest::isOpen);
    }

    private DeregistrationRequest signableRequest(RegistryIdentifier recordId) {
        DeregistrationRequest request = openRequest(recordId)
                .filter(r -> r.status() == Status.DRAFT || r.status() == Status.CORRECTIONS_REQUESTED)
                .orElseThrow(() -> new DomainException("Няма започнато заявление за заличаване, което да се подпише."));
        if (request.status() == Status.CORRECTIONS_REQUESTED && Instant.now().isAfter(request.deadline())) {
            throw new DomainException("Срокът за изпълнение на указанията изтече на "
                    + DEADLINE_FORMAT.format(request.deadline()) + " Оттеглете заявлението и започнете ново.");
        }
        return request;
    }

    private static String number(RegistryRecord record) {
        return record.registrationNumber().map(RegistrationNumber::value).orElse("");
    }

    private void journalChange(DeregistrationRequest request, Actor actor, String eventType, Map<String, String> details) {
        Map<String, String> payload = new HashMap<>(details);
        payload.put("registryRecordId", request.registryRecordId().toString());
        payload.put("status", request.status().name());
        journal.append(DeregistrationRequestChanged.of(request.id(), actor, eventType), PayloadJson.serialize(payload));
    }

    /** Вътрешна кутия на партидата + е-писмо до декларирания адрес (огледално на М01). Никога не хвърля. */
    private void notifyRecord(RegistryRecord record, String templateCode, Map<String, String> extra, Actor actor) {
        Map<String, String> params = new HashMap<>(extra);
        params.put("name", Objects.toString(record.particulars().displayName(), ""));
        params.put("registrationNumber", number(record));
        Optional<NotificationTarget> target = Optional.of(new NotificationTarget.ForRegistryRecord(record.id()));
        sendNotification.sendUsingTemplate(target, NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                templateCode, params, actor);
        Optional.ofNullable(record.particulars().email()).filter(e -> !e.isBlank())
                .ifPresent(email -> sendNotification.sendUsingTemplate(target, NotificationChannel.EMAIL,
                        Optional.of(email), templateCode, params, actor));
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
