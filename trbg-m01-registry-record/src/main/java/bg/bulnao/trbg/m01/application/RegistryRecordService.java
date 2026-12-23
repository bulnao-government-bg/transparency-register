package bg.bulnao.trbg.m01.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.*;
import bg.bulnao.trbg.m01.port.out.RegistrationNumberGenerator;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Реализация на входните портове на М01. Всяка команда следва един и същ модел:
 * зареди агрегата (ако вече съществува) → извикай метод на {@link RegistryRecord},
 * който връща домейн събитието → запиши новото състояние в проекцията
 * ({@link RegistryRecordRepository}) → журнализирай събитието през М12
 * ({@link AppendJournalEntry}, единственият публичен вход към журнала).
 */
@Service
public class RegistryRecordService implements SubmitRegistration, CompleteRegistration,
        ChangeParticulars, DeregisterRegistryRecord, FindRegistryRecord, ReviewSubmission,
        FindMyRegistryRecords, AddDraftActs, CleanupDraftRegistrations, DiscardDraftRegistration {

    private final RegistryRecordRepository repository;
    private final RegistrationNumberGenerator registrationNumberGenerator;
    private final AppendJournalEntry journal;
    private final SendNotification sendNotification;
    private final String publicBaseUrl;

    public RegistryRecordService(RegistryRecordRepository repository,
                                  RegistrationNumberGenerator registrationNumberGenerator,
                                  AppendJournalEntry journal, SendNotification sendNotification,
                                  @Value("${trbg.public.base-url}") String publicBaseUrl) {
        this.repository = repository;
        this.registrationNumberGenerator = registrationNumberGenerator;
        this.journal = journal;
        this.sendNotification = sendNotification;
        this.publicBaseUrl = publicBaseUrl;
    }

    /** Само вътрешна пощенска кутия. Никога не хвърля — {@code SendNotification} поглъща провала. */
    private void notify(RegistryIdentifier registryRecordId, String subject, String body, Actor actor) {
        sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRegistryRecord(registryRecordId)),
                NotificationChannel.INTERNAL_INBOX, Optional.empty(), subject, body, actor);
    }

    /** Вътрешна кутия + е-писмо до декларирания адрес (ако има) — за събитията, които
     * променят правното положение на представителя (виж docs/email-notifications.md).
     * Текстът е шаблон в М10 ({@code templateCode}, V50). Никога не хвърля. */
    private void notifyWithEmail(RegistryRecord record, String templateCode, Map<String, String> extraParams,
                                 Actor actor) {
        Map<String, String> params = new HashMap<>(extraParams);
        params.put("name", Objects.toString(record.particulars().displayName(), ""));
        params.put("registrationNumber", record.registrationNumber().map(RegistrationNumber::value).orElse(""));
        Optional<NotificationTarget> target = Optional.of(new NotificationTarget.ForRegistryRecord(record.id()));
        sendNotification.sendUsingTemplate(target, NotificationChannel.INTERNAL_INBOX, Optional.empty(),
                templateCode, params, actor);
        Optional.ofNullable(record.particulars().email()).filter(e -> !e.isBlank())
                .ifPresent(email -> sendNotification.sendUsingTemplate(target, NotificationChannel.EMAIL,
                        Optional.of(email), templateCode, params, actor));
    }

    private void notifyRole(Actor.Role role, String subject, String body, Actor actor) {
        sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRole(role)),
                NotificationChannel.INTERNAL_INBOX, Optional.empty(), subject, body, actor);
    }

    @Override
    @Transactional
    public RegistryIdentifier submit(EntryType entryType, Particulars particulars, Optional<Principal> principal,
                                      List<String> policyAreas, List<String> areaOfInterest,
                                      List<DraftActReference> draftActs, UUID accountId, Actor actor) {
        requireNoActiveDuplicate(entryType, particulars, principal);
        RegistryRecord.Submission submission = RegistryRecord.submit(
                entryType, particulars, principal.orElse(null), policyAreas, areaOfInterest, draftActs,
                accountId, actor);
        repository.save(submission.record());
        journal.append(submission.event(), PayloadJson.serialize(particulars));
        return submission.record().id();
    }

    /** Едно лице/дружество може да има най-много ЕДНА активна безвъзмездна партида, и най-много
     * ЕДНА активна възмездна партида на възложител (много възмездни партиди са позволени, но
     * всяка към различен възложител) — виж {@link RegistrationStatus#ACTIVE_FOR_UNIQUENESS} и
     * partial unique индексите в V23__m01_active_partida_uniqueness.sql, които са реалният
     * guard при конкурентно подаване; тази проверка е само за дружелюбно съобщение на честия път. */
    private void requireNoActiveDuplicate(EntryType entryType, Particulars particulars, Optional<Principal> principal) {
        IdentityKey declarant = IdentityKey.of(particulars);
        Optional<IdentityKey> principalKey = principal.map(IdentityKey::of);
        if (repository.existsActiveDuplicate(declarant, principalKey)) {
            String subject = entryType == EntryType.NATURAL_PERSON ? "лице" : "дружество";
            String message = principalKey.isPresent()
                    ? "Вече има активна възмездна партида за това " + subject + " към същия възложител."
                    : "Вече има активна безвъзмездна партида за това " + subject + ".";
            throw new DomainException(message);
        }
    }

    @Override
    @Transactional
    public RegistrationNumber register(RegistryIdentifier id, Actor actor) {
        return register(lockAndLoad(id), actor);
    }

    @Override
    @Transactional
    public RegistrationNumber approve(RegistryIdentifier id, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        if (record.status() != RegistrationStatus.UNDER_REVIEW) {
            throw new DomainException("Партидата не очаква преглед — опреснете работния списък.");
        }
        return register(record, actor);
    }

    private RegistrationNumber register(RegistryRecord record, Actor actor) {
        RegistryIdentifier id = record.id();
        RegistrationNumber number = registrationNumberGenerator.next();
        var event = record.register(number, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new RegisteredPayload(number.value())));
        notifyWithEmail(record, "REGISTRY_RECORD_REGISTERED", Map.of(
                "registryUrl", publicBaseUrl + "/registry/" + number.value(),
                "accountUrl", publicBaseUrl + "/account/registrations/" + id), actor);
        return number;
    }

    @Override
    @Transactional
    public void changeParticulars(RegistryIdentifier id, Particulars newParticulars, Optional<Principal> newPrincipal,
                                   List<String> policyAreas, List<String> areaOfInterest, Actor actor, String systemNote) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.changeParticulars(newParticulars, newPrincipal, policyAreas, areaOfInterest, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(
                new ParticularsChangedPayload(newParticulars, newPrincipal.orElse(null), policyAreas, areaOfInterest, systemNote)));
    }

    @Override
    @Transactional
    public void deregisterByRequest(RegistryIdentifier id, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.deregisterByRequest(actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new DeregisteredPayload(event.deregistrationType(), event.reason())));
        notifyWithEmail(record, "REGISTRY_RECORD_DEREGISTERED_BY_REQUEST", Map.of("deregisteredAt",
                java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy").format(
                        event.occurredAt().atZone(java.time.ZoneId.of("Europe/Sofia")))), actor);
    }

    @Override
    @Transactional
    public void deregisterOfficially(RegistryIdentifier id, String reason, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.deregisterOfficially(reason, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new DeregisteredPayload(event.deregistrationType(), event.reason())));
        notifyWithEmail(record, "REGISTRY_RECORD_DEREGISTERED_OFFICIALLY",
                Map.of("reason", Objects.toString(reason, "")), actor);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RegistryRecord> findById(RegistryIdentifier id) {
        return repository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegistryRecord> findByStatus(RegistrationStatus status) {
        return repository.findByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RegistryRecord> findByRegistrationNumber(String registrationNumber) {
        return repository.findByRegistrationNumber(registrationNumber);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegistryRecord> findByDeclarant(IdentityKey declarant) {
        return repository.findByDeclarant(declarant);
    }

    /** "Моите регистрации" — вече включва и DRAFT партиди (2026-08-20): недовършено
     * вписване, при което декларацията по чл. 5, ал. 7 все още не е подадена, вече се
     * показва с действие "Подай декларация" (resume на стъпка 2), вместо да е скрито до
     * нощното служебно заличаване. Виж {@link RegistrationStatus#DRAFT}.
     *
     * <p>Разширено (2026-08-20): вече връща и партиди, достъпни само чрез самоличностно
     * съвпадение (не accountId) — виж {@link RegistryRecord#isAccessibleBy} и
     * docs/superpowers/specs/2026-08-20-identity-based-registry-access-design.md. */
    @Override
    @Transactional(readOnly = true)
    public List<RegistryRecord> findAccessibleBy(UUID accountId, String personIdentifier) {
        return repository.findAccessibleBy(accountId, personIdentifier);
    }

    /** Служебно заличаване на недовършени партиди (DRAFT) — извиква се от нощната
     * планирана задача ({@code DraftCleanupScheduler}); партидата никога не е била
     * официално "заявена" (чл. 7, ал. 4), затова се трие изцяло, не се статус-маркира. */
    @Override
    @Transactional
    public int cleanupDrafts() {
        return repository.deleteByStatus(RegistrationStatus.DRAFT);
    }

    /** Подателят зарязва своя недовършена чернова. Проверката за собственост е в
     * контролера ({@code loadAccessibleOrThrow}); тук пазим само инварианта, че се трие
     * само DRAFT (нищо публично не изчезва). Без журнален запис — черновата никога не е
     * била „заявена" по чл. 7, ал. 4. */
    @Override
    @Transactional
    public void discardDraft(RegistryIdentifier id, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        if (record.status() != RegistrationStatus.DRAFT) {
            throw new DomainException("Може да се зарязва само недовършена чернова (DRAFT), не подадена партида.");
        }
        repository.deleteById(id);
    }

    @Override
    @Transactional
    public void addDraftActs(RegistryIdentifier id, List<DraftActReference> newDraftActs, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.addDraftActs(newDraftActs, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new DraftActsAddedPayload(event.addedDraftActs())));
    }

    @Override
    @Transactional
    public void markUnderReview(RegistryIdentifier id, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.markUnderReview(actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(record.particulars()));
        notify(id, "Партидата е в проверка", "Партида " + id + " е в процес на проверка.", actor);
        notifyRole(Actor.Role.AUDIT_OFFICE_OFFICIAL, "Нова партида очаква преглед",
                "Партида " + id + " очаква преглед в работния списък.", actor);
    }

    @Override
    @Transactional
    public void requestCorrections(RegistryIdentifier id, String instructions, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.requestCorrections(instructions, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new CorrectionsPayload(instructions)));
    }

    @Override
    @Transactional
    public void deleteSubmissionData(RegistryIdentifier id, String reason, Actor actor) {
        RegistryRecord record = lockAndLoad(id);
        var event = record.deleteSubmissionData(reason, actor);
        repository.save(record);
        journal.append(event, PayloadJson.serialize(new DeletionPayload(reason)));
        notifyWithEmail(record, "REGISTRY_RECORD_SUBMISSION_DELETED",
                Map.of("reason", Objects.toString(reason, "")), actor);
    }

    /** Заключване ПРЕДИ прочитането: save() записва всички колони, затова действие върху остаряло копие би
     * върнало назад паралелно (напр. служебно заличена партида отново става вписана). */
    private RegistryRecord lockAndLoad(RegistryIdentifier id) {
        journal.lockChain(id);
        return repository.findById(id)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
    }

    private record RegisteredPayload(String registrationNumber) {
    }

    /** Журнален payload за "Промяна на обстоятелства" — за пълнота на одитната следа включва и
     * новите policyAreas/areaOfInterest, новия возложител (ако има) и {@code systemNote} (виж
     * {@link ChangeParticulars#changeParticulars} — не-null само за служебна корекция, напр. М03
     * равнението, за да се различава в М12 от потребителска промяна). */
    private record ParticularsChangedPayload(Particulars particulars, Principal principal, List<String> policyAreas,
                                              List<String> areaOfInterest, String systemNote) {
    }

    private record DeregisteredPayload(DeregistrationType type, String reason) {
    }

    private record CorrectionsPayload(String instructions) {
    }

    private record DeletionPayload(String reason) {
    }

    private record DraftActsAddedPayload(List<DraftActReference> addedDraftActs) {
    }
}
