package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.LegalDeadline;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.EntityIdentity;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.LegalEntityPrincipal;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonPrincipal;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m01.port.in.CompleteRegistration;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.ReviewSubmission;
import bg.bulnao.trbg.m02.domain.Declaration;
import bg.bulnao.trbg.m02.domain.DeclarationAttachment;
import bg.bulnao.trbg.m02.domain.DeclarationSignature;
import bg.bulnao.trbg.m02.domain.DeclarantCapacity;
import bg.bulnao.trbg.m02.domain.event.DeclarationRejected;
import bg.bulnao.trbg.m02.domain.event.DeclarationSubmitted;
import bg.bulnao.trbg.m02.port.in.ListDeclarationDocuments;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration;
import bg.bulnao.trbg.m02.port.out.DeclarationRepository;
import bg.bulnao.trbg.m02.port.out.DeclarationSealRepository;
import bg.bulnao.trbg.m08.domain.SignatureFormat;
import bg.bulnao.trbg.m08.domain.SignatureValidationResult;
import bg.bulnao.trbg.m08.port.out.QualifiedSignatureValidationPort;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject.EntityStatus;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject.SubjectStatus;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import bg.bulnao.trbg.m12.domain.JournalRecord;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import bg.bulnao.trbg.m12.port.in.ReadJournal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Оркестрира декларацията: валидира подписа през М08, персистира декларацията,
 * и при валиден подпис или:
 * <ul>
 *   <li>завършва вписването директно през М01.CompleteRegistration
 *       (SELF/LEGAL_REPRESENTATIVE — чл. 6, ал. 3 от Наредбата: без одобрение), или</li>
 *   <li>поставя партидата в проверка през М01.ReviewSubmission
 *       (AUTHORIZED_PERSON — чл. 7, ал. 1: минава през работния списък на М03).</li>
 * </ul>
 * Всеки резултат (приета/в проверка/отхвърлена) се журнализира през М12.
 *
 * <p>Всяка качена декларация се проверява през {@link QualifiedSignatureValidationPort} срещу
 * печата на СВОЯ подписващ ({@link DeclarationSealRepository}) и срещу ЕГН/ЛНЧ на същия
 * подписващ (за ЮЛ — никога ЕИК). Достатъчността на подписите решава {@link SigningRequirement}.
 */
@Service
public class DeclarationService implements SubmitDeclaration, ListDeclarationDocuments {

    private static final Logger log = LoggerFactory.getLogger(DeclarationService.class);
    /** ponytail: JVM-локален throttle за админ алармата — само 1 инстанция на trbg-app,
     * достатъчно за текущия деплой (виж CLAUDE.md за аналогичния лимит в JournalService). */
    private static final Duration ALERT_THROTTLE = Duration.ofMinutes(15);
    private static final DateTimeFormatter DEADLINE_DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy 'г.'").withZone(ZoneId.of("Europe/Sofia"));

    private final QualifiedSignatureValidationPort signatureValidationPort;
    private final FindRegistryRecord findRegistryRecord;
    private final CompleteRegistration completeRegistration;
    private final ReviewSubmission reviewSubmission;
    private final DeclarationRepository declarationRepository;
    private final DeclarationSealRepository sealRepository;
    private final AppendJournalEntry journal;
    private final SendNotification sendNotification;
    private final LookupRegistrySubject lookupRegistrySubject;
    private final EmailSenderPort emailSender;
    private final ReadJournal readJournal;
    private final TransactionTemplate tx;
    private final String alertTo;
    private final AtomicReference<Instant> lastAlertSentAt = new AtomicReference<>(Instant.EPOCH);

    public DeclarationService(QualifiedSignatureValidationPort signatureValidationPort,
                               FindRegistryRecord findRegistryRecord,
                               CompleteRegistration completeRegistration,
                               ReviewSubmission reviewSubmission,
                               DeclarationRepository declarationRepository,
                               DeclarationSealRepository sealRepository,
                               AppendJournalEntry journal, SendNotification sendNotification,
                               LookupRegistrySubject lookupRegistrySubject, EmailSenderPort emailSender,
                               ReadJournal readJournal, PlatformTransactionManager transactionManager,
                               @Value("${trbg.regix.alert-to:}") String alertTo) {
        this.signatureValidationPort = signatureValidationPort;
        this.findRegistryRecord = findRegistryRecord;
        this.completeRegistration = completeRegistration;
        this.reviewSubmission = reviewSubmission;
        this.declarationRepository = declarationRepository;
        this.sealRepository = sealRepository;
        this.journal = journal;
        this.sendNotification = sendNotification;
        this.lookupRegistrySubject = lookupRegistrySubject;
        this.emailSender = emailSender;
        this.readJournal = readJournal;
        this.tx = new TransactionTemplate(transactionManager);
        this.alertTo = alertTo == null ? "" : alertTo.trim();
    }

    /** Без обща транзакция: справките в RegiX и проверката на подписите (OCSP/CRL) са мрежови извиквания с
     * таймаути от десетки секунди — в транзакция биха държали връзка с базата и ключалката на партидата,
     * и десетина паралелни подавания при бавен RegiX изчерпват пула. Записът е накрая, в кратка
     * транзакция, която приема резултата само ако партидата не е променена междувременно. */
    @Override
    public Outcome submit(RegistryIdentifier registryRecordId, DeclarantCapacity capacity,
                           String declarantFullName, String declarantNationalId,
                           List<SignedDeclaration> declarations, Optional<byte[]> authorizationDocument,
                           List<Attachment> attachments, UUID accountId, Actor actor) {

        RegistryRecord record = findRegistryRecord.findById(registryRecordId)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + registryRecordId));
        // Декларация се приема само докато вписването реално тече — партида, която вече
        // е вписана/заличена, не може да получава нови (задължително отхвърлени) опити.
        // Затваря повърхността за спам с чужди партиди (виж код ревюто): без тази проверка
        // произволен self-service потребител може безкрайно да подава фалшиви декларации
        // срещу вече приключена чужда партида.
        if (record.status() != RegistrationStatus.DRAFT && record.status() != RegistrationStatus.SUBMITTED
                && record.status() != RegistrationStatus.CORRECTIONS_REQUESTED) {
            throw new DomainException(
                    "Партидата не приема декларация в текущия си статус.");
        }
        boolean correcting = record.status() == RegistrationStatus.CORRECTIONS_REQUESTED;
        List<JournalRecord> history = correcting ? readJournal.readChain(registryRecordId) : List.of();
        if (correcting) {
            requireCorrectionsDeadline(history);
        }
        // Нередовности само за допълнителни документи: при непроменени данни приетите по-рано подписи и
        // пълномощното важат и се пренасят в новото подаване — длъжностното лице вижда пълния комплект.
        Optional<Declaration> previous = correcting ? declarationRepository.findLatestAccepted(registryRecordId)
                : Optional.empty();
        Optional<Declaration> stillValid = previous.filter(p -> !p.signatures().isEmpty() && history.stream()
                .noneMatch(e -> e.eventType().equals("ParticularsChanged") && e.occurredAt().isAfter(p.submittedAt())));
        boolean documentsOnly = declarations.isEmpty();
        requireFiles(documentsOnly, authorizationDocument.isPresent() || (attachments != null && !attachments.isEmpty()),
                correcting, stillValid.isPresent());
        Optional<byte[]> authorization = authorizationDocument
                .or(() -> stillValid.flatMap(Declaration::authorizationDocument));
        if (capacity == DeclarantCapacity.AUTHORIZED_PERSON && authorization.isEmpty()) {
            throw new DomainException("Деклариращият не е самото лице/законен представител — прикачете подписаните "
                    + "декларации и пълномощно.");
        }
        List<Person> signers = DeclarationPreviewService.signers(record);
        Set<String> signedIds = new HashSet<>();
        List<Person> signing = new ArrayList<>();
        List<DeclarationSealRepository.Seal> seals = new ArrayList<>();
        for (SignedDeclaration d : declarations) {
            if (d.document() == null || d.document().length == 0) {
                throw new DomainException("Липсва документ за подписващия " + d.signerIdentifier() + ".");
            }
            requirePdf(d.document(), "Подписаната декларация трябва да е във формат PDF.",
                    "Подписана декларация надвишава 10 MB.");
            if (!signedIds.add(d.signerIdentifier())) {
                throw new DomainException(
                        "Повече от една декларация за един и същ подписващ: " + d.signerIdentifier() + ".");
            }
            Person signer = signers.stream().filter(p -> p.identifier().equals(d.signerIdentifier())).findFirst()
                    .orElseThrow(() -> new DomainException(
                            "Лицето " + d.signerIdentifier() + " не е подписващ по тази партида."));
            seals.add(sealRepository.find(registryRecordId, signer.identifier())
                    .filter(seal -> !DeclarationPreviewService.isStale(seal, record))
                    .orElseThrow(() -> new DomainException("Свалете декларацията за " + signer.fullName()
                            + " отново и я подпишете — няма запечатан образец с актуалните данни.")));
            signing.add(signer);
        }
        List<DeclarationSignature> carried = stillValid.map(Declaration::signatures).orElse(List.of()).stream()
                .filter(s -> !signedIds.contains(s.signerIdentifier()))
                .map(s -> new DeclarationSignature(RegistryIdentifier.generate(), s.signerIdentifier(),
                        s.signerFullName(), s.validationResult(), s.document()))
                .toList();
        carried.forEach(s -> signedIds.add(s.signerIdentifier()));
        validateAttachments(attachments);
        authorizationDocument.ifPresent(document -> requirePdf(document, "Пълномощното трябва да е във формат PDF.",
                "Пълномощното надвишава 10 MB."));

        // Партида с починал/заличен субект не се подава — виж requireLivingSubjects. Преди подписа:
        // по-евтина проверка, не хаби реална крипто-валидация върху обречено подаване.
        SigningInfo signingInfo = requireLivingSubjects(registryRecordId, record, accountId, actor);

        // ФЛ: изискването е подписът на самото лице — вече гарантиран (има точно един подписващ и
        // декларациите не са празни). ЮЛ: според начина на представляване по ТР.
        Optional<String> reviewNote = Optional.empty();
        if (record.particulars() instanceof LegalEntityParticulars lp) {
            SigningRequirement.Result r = SigningRequirement.evaluate(signingInfo, lp.representatives(), signedIds);
            if (r.verdict() == SigningRequirement.Verdict.NOT_SATISFIED) {
                throw new DomainException(r.note().orElse("Недостатъчни подписи."));
            }
            if (r.verdict() == SigningRequirement.Verdict.REVIEW) {
                reviewNote = r.note();
            }
        }

        List<DeclarationSignature> signatures = new ArrayList<>();
        String firstFailure = null;
        for (int i = 0; i < declarations.size(); i++) {
            Person signer = signing.get(i);
            byte[] document = signatureValidationPort.signedRevision(declarations.get(i).document());
            SignatureValidationResult result = signatureValidationPort.validate(
                    document, SignatureFormat.PADES, seals.get(i).hash(), signer.identifier());
            signatures.add(new DeclarationSignature(RegistryIdentifier.generate(), signer.identifier(),
                    signer.fullName(), result, document));
            if (!result.valid() && firstFailure == null) {
                firstFailure = "Декларацията на " + signer.fullName() + ": "
                        + result.failureReasonOptional().orElse("невалиден подпис");
            }
        }
        signatures.addAll(carried);
        List<DeclarationAttachment> newAttachments = (attachments == null ? List.<Attachment>of() : attachments).stream()
                .map(a -> new DeclarationAttachment(RegistryIdentifier.generate(),
                        a.description() == null ? Optional.empty() : a.description(), a.document()))
                .toList();
        List<DeclarationAttachment> savedAttachments = new ArrayList<>(newAttachments);
        previous.map(Declaration::attachments).orElse(List.of()).forEach(a -> savedAttachments.add(
                new DeclarationAttachment(RegistryIdentifier.generate(), a.description(), a.document())));
        SignatureValidationResult overall = signatures.stream().map(DeclarationSignature::validationResult)
                .filter(r -> !r.valid()).findFirst().orElse(signatures.get(0).validationResult());

        Declaration declaration = new Declaration(
                RegistryIdentifier.generate(), registryRecordId, declarantFullName, declarantNationalId,
                capacity, SignatureFormat.PADES, overall, Instant.now(), authorization,
                Optional.empty(), signatures, savedAttachments);
        Optional<String> note = reviewNote;
        String failure = firstFailure;
        String newDocuments = describeNew(authorizationDocument.isPresent(), newAttachments);
        return tx.execute(status -> {
            journal.lockChain(registryRecordId); // преди прочитането — нощната задача по чл. 7, ал. 3 изчаква
            requireUnchanged(record, findRegistryRecord.findById(registryRecordId));
            return store(record, declaration, note, failure, documentsOnly, newDocuments, actor);
        });
    }

    /** Какво трябва да носи подаването; {@code stillValid}: важат ли подписаните преди указанията декларации. */
    static void requireFiles(boolean noDeclarations, boolean otherFiles, boolean correcting, boolean stillValid) {
        if (!noDeclarations) {
            return;
        }
        if (!correcting) {
            throw new DomainException("Прикачете поне една подписана декларация.");
        }
        if (!stillValid) {
            throw new DomainException("По-рано подписаната декларация не важи за текущите данни по партидата — "
                    + "изтеглете новата декларация, подпишете я и я приложете.");
        }
        if (!otherFiles) {
            throw new DomainException("Приложете поне един документ.");
        }
    }

    /** Новите файлове в известието до длъжностното лице — в списъка те са заедно с пренесените. */
    private static String describeNew(boolean authorization, List<DeclarationAttachment> attachments) {
        List<String> names = new ArrayList<>();
        if (authorization) {
            names.add("пълномощно");
        }
        attachments.forEach(a -> names.add(a.description().map(d -> "„" + d + "“").orElse("документ без описание")));
        return names.isEmpty() ? "" : " Нови документи: " + String.join(", ", names) + ".";
    }

    /** Проверките са направени върху {@code checked}; ако партидата вече е друга, резултатът им не важи. */
    static void requireUnchanged(RegistryRecord checked, Optional<RegistryRecord> current) {
        if (current.filter(r -> r.status() == checked.status()
                && Objects.equals(r.lastModifiedAt(), checked.lastModifiedAt())).isEmpty()) {
            throw new DomainException("Партидата е променена, докато подаването се обработваше — "
                    + "презаредете страницата и проверете състоянието ѝ, преди да подадете отново.");
        }
    }

    private Outcome store(RegistryRecord record, Declaration declaration, Optional<String> reviewNote,
                          String firstFailure, boolean documentsOnly, String newDocuments, Actor actor) {
        RegistryIdentifier registryRecordId = record.id();
        declarationRepository.save(declaration);

        if (!declaration.isAccepted()) {
            var event = new DeclarationRejected(
                    UUID.randomUUID(), declaration.id(), Instant.now(), actor, registryRecordId, firstFailure);
            journal.append(event, PayloadJson.serialize(new DeclarationPayload(declaration)));
            sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRegistryRecord(registryRecordId)),
                    NotificationChannel.INTERNAL_INBOX, Optional.empty(), "Декларацията е отхвърлена",
                    "Декларацията за партида " + registryRecordId + " е отхвърлена: " + firstFailure, actor);
            return Outcome.rejected(firstFailure);
        }

        var event = new DeclarationSubmitted(
                UUID.randomUUID(), declaration.id(), Instant.now(), actor, registryRecordId);
        journal.append(event, PayloadJson.serialize(new DeclarationPayload(declaration)));

        // Преценката за подписите трябва да стигне до длъжностното лице, по каквато и причина партидата
        // да отива за преглед.
        String signingMessage = reviewNote.map(n -> " Проверете и подписите: " + n + ".").orElse("");
        // Причината в отговора е без крайна точка — добавя я екранът.
        String signingReason = reviewNote.map(n -> "; проверете и подписите: " + n).orElse("");

        // Коригирана декларация/пълномощно след указани нередовности — независимо от
        // капацитета партидата се връща на длъжностното лице за нов преглед (чл. 7, ал. 2),
        // не се вписва директно, и служителят се уведомява.
        if (record.status() == RegistrationStatus.CORRECTIONS_REQUESTED) {
            reviewSubmission.markUnderReview(registryRecordId, actor);
            // Заявителят получава отделно потвърждение от markUnderReview („Партидата е в проверка").
            sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRole(Actor.Role.AUDIT_OFFICE_OFFICIAL)),
                    NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                    documentsOnly ? "Допълнителни документи за преглед" : "Коригирана декларация за преглед",
                    (documentsOnly
                            ? "Представителят на интереси е приложил допълнителни документи по партида " + registryRecordId
                                    + ". Данните не са променени и подписаната по-рано декларация важи."
                            : "Представителят на интереси е отстранил нередовностите и е подал наново декларация "
                                    + "за партида " + registryRecordId + ".")
                            + newDocuments + " Партидата е върната в работния списък." + signingMessage, actor);
            return Outcome.underReview((documentsOnly ? "приложени са допълнителни документи" : "подадена е коригирана декларация")
                    + " след дадени указания — длъжностното лице ще провери отстраняването на нередовностите"
                    + signingReason);
        }

        if (declaration.capacity() == DeclarantCapacity.AUTHORIZED_PERSON) {
            reviewSubmission.markUnderReview(registryRecordId, actor);
            reviewNote.ifPresent(note -> notifySigningReview(registryRecordId, note, actor));
            return Outcome.underReview("декларацията е подадена от упълномощено лице — длъжностното лице ще провери пълномощното"
                    + signingReason);
        }

        // Вписаният начин на управление/представляване (ТР 00080/00110) налага преценка —
        // не блокираме (данните могат да са непълни), а оставяме длъжностното лице да прецени.
        if (reviewNote.isPresent()) {
            reviewSubmission.markUnderReview(registryRecordId, actor);
            notifySigningReview(registryRecordId, reviewNote.get(), actor);
            return Outcome.underReview("от данните в Търговския регистър не може да се прецени дали подписите са достатъчни ("
                    + reviewNote.get() + ")");
        }

        var registrationNumber = completeRegistration.register(registryRecordId, actor);
        return Outcome.registered(registrationNumber);
    }

    /** Срокът тече от последните указания в журнала (както в работния списък на М03). */
    private static void requireCorrectionsDeadline(List<JournalRecord> history) {
        history.stream()
                .filter(e -> e.eventType().equals("CorrectionsRequested"))
                .map(JournalRecord::occurredAt)
                .max(Comparator.naturalOrder())
                .map(given -> LegalDeadline.endOf(given, LegalDeadline.REVIEW_DAYS))
                .filter(deadline -> Instant.now().isAfter(deadline))
                .ifPresent(deadline -> {
                    throw new DomainException("Срокът за изпълнение на указанията изтече на "
                            + DEADLINE_DATE.format(deadline) + " — корекция вече не може да се подаде.");
                });
    }

    private void notifySigningReview(RegistryIdentifier registryRecordId, String note, Actor actor) {
        sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRole(Actor.Role.AUDIT_OFFICE_OFFICIAL)),
                NotificationChannel.INTERNAL_INBOX, Optional.empty(), "Декларация за преглед — начин на представляване",
                "Партида " + registryRecordId + " е в проверка: " + note + ".", actor);
    }

    private static final int MAX_ATTACHMENTS = 5;
    private static final int MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024;
    private static final int MAX_DESCRIPTION = 256;

    static void requirePdf(byte[] b, String notPdf, String tooBig) {
        if (b == null || b.length < 5
                || !new String(b, 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1).equals("%PDF-")) {
            throw new DomainException(notPdf);
        }
        if (b.length > MAX_ATTACHMENT_BYTES) {
            throw new DomainException(tooBig);
        }
    }

    static void validateAttachments(List<Attachment> attachments) {
        if (attachments == null) {
            return;
        }
        if (attachments.size() > MAX_ATTACHMENTS) {
            throw new DomainException("Най-много " + MAX_ATTACHMENTS + " допълнителни документа.");
        }
        for (Attachment a : attachments) {
            requirePdf(a.document(), "Допълнителните документи трябва да са във формат PDF.",
                    "Допълнителен документ надвишава 10 MB.");
            if (a.description() != null && a.description().map(String::length).orElse(0) > MAX_DESCRIPTION) {
                throw new DomainException("Описанието на документ е най-много " + MAX_DESCRIPTION + " знака.");
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeclarationRepository.StoredDocument> list(RegistryIdentifier registryRecordId) {
        return declarationRepository.listLatestDocuments(registryRecordId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> download(RegistryIdentifier registryRecordId, String documentId) {
        return declarationRepository.findDocument(registryRecordId, documentId);
    }

    /**
     * Проверява през RegiX (М09) дали представителят на интереси, представителите на ЮЛ
     * (само ръчно въведените — {@link Person#isManuallyEntered()}; законните вече идват
     * потвърдени от ТР/БУЛСТАТ отговора) и възложителят (ако има) са живи/действащи. Хвърля
     * {@link bg.bulnao.trbg.kernel.DomainException}, ако установи починал/заличен субект, или
     * ако RegiX е недостъпен по време на проверката (и в този случай известява администратор —
     * виж {@link #alertAdmin}). Не се прилага за чужди (не-BG) ЮЛ — RegiX покрива само BG.
     *
     * <p>Отделно от жизнеността, за ЮЛ проверява и "връзката" — представител, деклариран като
     * законен (потвърден от ТР/БУЛСТАТ, {@code Person#source="REGIX"}), но отсъстващ от актуален,
     * НЕПРАЗЕН ТР/БУЛСТАТ списък представители, се събира в {@code spoofedRepresentatives} и спира
     * подаването заедно с всички останали проблеми, установени по-долу (не веднага — виж
     * {@code note()} по-долу за същия принцип): {@code source} идва от клиента, не може да му се
     * вярва сляпо (виж код ревюто от 2026-09-12) — иначе подаващият може да маркира ръчно въведен
     * представител като "REGIX", за да прескочи проверката му за жив/умрял по-долу. Празен списък
     * представители (ЮЛ намерено, но 0 представители в отговора) се третира като непотвърдено
     * (както {@code !found()}) — по-вероятно непълен/забавен отговор на регистъра, отколкото
     * реален spoof опит.
     */
    private SigningInfo requireLivingSubjects(RegistryIdentifier registryRecordId, RegistryRecord record,
                                               UUID accountId, Actor actor) {
        LookupContext ctx = LookupContext.registration(registryRecordId, registryRecordId.asUuid().toString(),
                accountId.toString());

        List<String> terminalSubjects = new ArrayList<>();
        List<String> spoofedRepresentatives = new ArrayList<>();
        boolean[] unavailable = {false};
        SigningInfo signingInfo = SigningInfo.UNKNOWN;

        switch (record.particulars()) {
            case NaturalPersonParticulars np ->
                    note(checkPersonStatus(np.person(), ctx, actor), "представителя на интереси", terminalSubjects, unavailable);
            case LegalEntityParticulars lp -> {
                EntityStatus entityStatus = checkEntityStatus(lp.identity(), ctx, actor);
                signingInfo = entityStatus.signing();
                note(entityStatus.status(), "юридическото лице представител на интереси", terminalSubjects, unavailable);
                boolean confirmable = entityStatus.found() && (!entityStatus.representativeNationalIds().isEmpty()
                        || !entityStatus.foreignRepresentatives().isEmpty());
                for (Person rep : lp.representatives()) {
                    if (rep.isManuallyEntered()) {
                        note(checkPersonStatus(rep, ctx, actor), "представителя " + rep.fullName(),
                                terminalSubjects, unavailable);
                    } else if (confirmable && !(isForeignRep(rep)
                            ? matchesForeign(rep, entityStatus.foreignRepresentatives())
                            : entityStatus.representativeNationalIds().contains(rep.identifier()))) {
                        spoofedRepresentatives.add(rep.fullName());
                    } else if (!confirmable) {
                        // Не можем да потвърдим твърдението "REGIX" — трети слой защита: проверка за
                        // жив/умрял, както при ръчно въведен представител.
                        note(checkPersonStatus(rep, ctx, actor), "представителя " + rep.fullName(),
                                terminalSubjects, unavailable);
                    }
                }
            }
        }
        record.principal().ifPresent(principal -> {
            switch (principal) {
                case NaturalPersonPrincipal np ->
                        note(checkPersonStatus(np.person(), ctx, actor), "възложителя", terminalSubjects, unavailable);
                case LegalEntityPrincipal lp ->
                        note(checkEntityStatus(lp.identity(), ctx, actor).status(), "юридическото лице възложител",
                                terminalSubjects, unavailable);
            }
        });

        if (unavailable[0]) {
            alertAdmin(registryRecordId);
            throw new DomainException(
                    "Проверката в първичните регистри (RegiX) не е достъпна в момента — не може да се "
                            + "потвърди статусът на всички лица в партидата. Опитайте отново по-късно.");
        }
        if (!terminalSubjects.isEmpty()) {
            throw new DomainException(
                    "Партидата не може да бъде подадена — по данни на първичните регистри е установен "
                            + "прекратен статус на: " + String.join(", ", terminalSubjects) + ".");
        }
        if (!spoofedRepresentatives.isEmpty()) {
            throw new DomainException(
                    "Партидата не може да бъде подадена — представител(и), декларирани като потвърдени от "
                            + "Търговския регистър, не фигурират сред актуално вписаните представляващи: "
                            + String.join(", ", spoofedRepresentatives) + " — проверете данните и подайте отново.");
        }
        return signingInfo;
    }

    private static boolean isForeignRep(Person rep) {
        return "OTHER".equalsIgnoreCase(rep.identifierType());
    }

    /** Чужденец без ЕГН/ЛНЧ: съвпадение по нормализирано име и дата (празна дата в регистъра не пречи). */
    private static boolean matchesForeign(Person rep, List<Manager> foreign) {
        String name = normName(rep.fullName());
        return foreign.stream().anyMatch(m -> normName(m.name().fullName()).equals(name)
                && (m.identifier() == null || m.identifier().isBlank() || m.identifier().equals(rep.identifier())));
    }

    private static String normName(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s\\u00A0]+", " ").trim();
    }

    private static void note(SubjectStatus status, String label, List<String> terminalSubjects, boolean[] unavailable) {
        if (status == SubjectStatus.TERMINAL) {
            terminalSubjects.add(label);
        } else if (status == SubjectStatus.UNAVAILABLE) {
            unavailable[0] = true;
        }
    }

    private SubjectStatus checkPersonStatus(Person person, LookupContext ctx, Actor actor) {
        return lookupRegistrySubject.checkPersonAlive(person.identifier(), person.identifierType(), ctx, actor);
    }

    private EntityStatus checkEntityStatus(EntityIdentity identity, LookupContext ctx, Actor actor) {
        if (!"BG".equalsIgnoreCase(identity.registrationCountry())) {
            return new EntityStatus(SubjectStatus.OK, false, List.of()); // RegiX покрива само български ЕИК/БУЛСТАТ
        }
        return lookupRegistrySubject.checkEntityAlive(identity.identifier(), ctx, actor);
    }

    /** Известява администратор при недостъпен RegiX по време на submit-time проверката —
     * throttle-нато (виж {@link #ALERT_THROTTLE}), за да не наводни пощата при продължителен срив. */
    private void alertAdmin(RegistryIdentifier registryRecordId) {
        if (alertTo.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        Instant prev = lastAlertSentAt.get();
        if (Duration.between(prev, now).compareTo(ALERT_THROTTLE) < 0 || !lastAlertSentAt.compareAndSet(prev, now)) {
            return;
        }
        try {
            emailSender.send(alertTo, "[TRBg] RegiX недостъпен при подаване на декларация",
                    "Партида " + registryRecordId + " не можа да бъде подадена — RegiX не отговори при проверка "
                            + "за прекратен статус на участващите лица.\n\n"
                            + "Провери връзката/сертификата (docs/regix-setup.md) или временно изключи "
                            + "проверката с TRBG_REGIX_NATURAL_PERSON_LOOKUP_ENABLED=false, ако RegiX ще е "
                            + "недостъпен продължително.");
        } catch (RuntimeException e) {
            log.error("Неуспешна е-мейл аларма за RegiX недостъпност до {}", alertTo, e);
        }
    }

    /** Journal payload без {@code authorizationDocument} — суровите PDF байтове не принадлежат
     * в журналния запис (аналогично на {@code UserAccount.authorizationOrderDocument} в М08,
     * което също не се журнализира); самата декларация остава достъпна през {@code DeclarationRepository}. */
    private record DeclarationPayload(String declarantFullName, String declarantNationalId, String capacity,
                                       String signatureFormat, boolean signatureValid, boolean hasAuthorizationDocument,
                                       List<String> signers, int attachmentCount) {
        DeclarationPayload(Declaration d) {
            this(d.declarantFullName(), d.declarantNationalId(), d.capacity().name(), d.signatureFormat().name(),
                    d.isAccepted(), d.authorizationDocument().isPresent(),
                    d.signatures().stream().map(DeclarationSignature::signerIdentifier).toList(),
                    d.attachments().size());
        }
    }
}
