package bg.bulnao.trbg.m01.domain;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.event.*;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Партида на представител на интереси — агрегатен корен на М01.
 *
 * <p>Не е сам по себе си event-sourced (не се възстановява от журнала при всяко
 * зареждане в тази версия на скелета) — командните методи мутират състоянието
 * "in place" и връщат съответното домейн събитие, което извикващият (application
 * слой) подава на М12 за журнализиране и на собствената проекция за материализиране.
 * Виж {@code RegistryRecordService}.
 *
 * <p>Преходите следват точно нормативно фиксираните състояния по чл. 7, ал. 4
 * от Наредбата (виж {@link RegistrationStatus}).
 */
public final class RegistryRecord {

    private final RegistryIdentifier id;
    private final EntryType entryType;
    private Particulars particulars;
    private Principal principal; // nullable — присъства ⇔ declPayFree = PAY (виж Principal)
    private List<String> policyAreas; // код(ове) от номенклатура POLICYAREAS (М11) — 1..*
    private List<String> areaOfInterest; // код(ове) от номенклатура AREAOFINTEREST (М11) — 1..*
    private List<DraftActReference> draftActs; // 1..*
    private RegistrationStatus status;
    private RegistrationNumber registrationNumber; // nullable до вписване
    private DeregistrationType deregistrationType; // nullable до заличаване
    private final UUID accountId; // nullable — собственик на партидата (М08), виж V13__m01_account_owner.sql
    private String sealedDeclarationHash; // nullable, мутируемо — SHA-256 на подпечатания PDF, виж V21__m01_sealed_declaration_hash.sql
    private byte[] sealedDeclarationDocument; // nullable, мутируемо — самият PDF, виж V22__m01_sealed_declaration_document.sql
    private Instant lastModifiedAt; // винаги зададено от адаптера при save() (виж V26__m01_last_modified_at.sql), не от домейн командите
    private Instant registeredAt; // nullable до вписване (V56)
    private Instant deregisteredAt; // nullable до заличаване (V56)
    private String deregistrationReason; // nullable до заличаване (V56)

    private RegistryRecord(RegistryIdentifier id, EntryType entryType, Particulars particulars,
                            Principal principal, List<String> policyAreas, List<String> areaOfInterest,
                            List<DraftActReference> draftActs, RegistrationStatus status,
                            RegistrationNumber registrationNumber, DeregistrationType deregistrationType,
                            UUID accountId) {
        this.id = Objects.requireNonNull(id, "id");
        this.entryType = Objects.requireNonNull(entryType, "entryType");
        this.particulars = Objects.requireNonNull(particulars, "particulars");
        this.principal = principal;
        this.policyAreas = requireNonEmpty(policyAreas, "policyAreas");
        this.areaOfInterest = requireNonEmpty(areaOfInterest, "areaOfInterest");
        this.draftActs = requireNonEmpty(draftActs, "draftActs");
        this.status = Objects.requireNonNull(status, "status");
        this.registrationNumber = registrationNumber;
        this.deregistrationType = deregistrationType;
        this.accountId = accountId;
    }

    private static <T> List<T> requireNonEmpty(List<T> list, String fieldName) {
        List<T> copy = list == null ? List.of() : List.copyOf(list);
        if (copy.isEmpty()) {
            throw new DomainException("Полето \"%s\" изисква поне една стойност (spec: cardinality 1..*)."
                    .formatted(fieldName));
        }
        return copy;
    }

    /**
     * Заявяване на ново вписване (чл. 15 ЗППИ; чл. 5–6 от Наредбата).
     * Връща новосъздадената партида заедно с първото ѝ журнално събитие.
     */
    public static Submission submit(EntryType entryType, Particulars particulars, Principal principal,
                                     List<String> policyAreas, List<String> areaOfInterest,
                                     List<DraftActReference> draftActs, UUID accountId, Actor actor) {
        if (entryType != particulars.entryType()) {
            throw new DomainException("Вид на партидата (%s) не съответства на вида обстоятелства (%s)"
                    .formatted(entryType, particulars.entryType()));
        }
        RegistryRecord record = new RegistryRecord(RegistryIdentifier.generate(), entryType, particulars,
                principal, policyAreas, areaOfInterest, draftActs, RegistrationStatus.DRAFT, null, null,
                accountId);
        record.lastModifiedAt = Instant.now();
        RegistryRecordSubmitted event = new RegistryRecordSubmitted(
                UUID.randomUUID(), record.id, Instant.now(), actor, entryType);
        return new Submission(record, event);
    }

    /**
     * Възстановяване на агрегата от съхранено състояние (проекцията в
     * {@code RegistryRecordRepositoryAdapter}). Не е за ползване от домейн/application
     * логика извън адаптера за персистентност — не журнализира и не валидира преходи.
     */
    public static RegistryRecord restore(RegistryIdentifier id, EntryType entryType, Particulars particulars,
                                          Principal principal, List<String> policyAreas, List<String> areaOfInterest,
                                          List<DraftActReference> draftActs, RegistrationStatus status,
                                          RegistrationNumber registrationNumber, DeregistrationType deregistrationType,
                                          UUID accountId, String sealedDeclarationHash) {
        return restore(id, entryType, particulars, principal, policyAreas, areaOfInterest, draftActs, status,
                registrationNumber, deregistrationType, accountId, sealedDeclarationHash, null);
    }

    /** Огледално на 12-параметровия {@link #restore}, плюс самия подпечатан PDF (виж
     * {@link #sealedDeclarationDocument}) — отделен overload, за да не се пипат десетките
     * съществуващи тестови call sites на стария сигнатур, които не се интересуват от PDF байтовете. */
    public static RegistryRecord restore(RegistryIdentifier id, EntryType entryType, Particulars particulars,
                                          Principal principal, List<String> policyAreas, List<String> areaOfInterest,
                                          List<DraftActReference> draftActs, RegistrationStatus status,
                                          RegistrationNumber registrationNumber, DeregistrationType deregistrationType,
                                          UUID accountId, String sealedDeclarationHash,
                                          byte[] sealedDeclarationDocument) {
        return restore(id, entryType, particulars, principal, policyAreas, areaOfInterest, draftActs, status,
                registrationNumber, deregistrationType, accountId, sealedDeclarationHash, sealedDeclarationDocument,
                Instant.EPOCH);
    }

    /** Огледално на 13-параметровия {@link #restore}, плюс {@link #lastModifiedAt} — отделен
     * overload по същата причина (десетки съществуващи тестови call sites). Default
     * {@link Instant#EPOCH} за старите overload-и запазва предишното поведение (self-service
     * заличаване без времево ограничение) за тестове, които не се интересуват от датата —
     * реалният адаптер винаги подава истинската стойност от базата. */
    public static RegistryRecord restore(RegistryIdentifier id, EntryType entryType, Particulars particulars,
                                          Principal principal, List<String> policyAreas, List<String> areaOfInterest,
                                          List<DraftActReference> draftActs, RegistrationStatus status,
                                          RegistrationNumber registrationNumber, DeregistrationType deregistrationType,
                                          UUID accountId, String sealedDeclarationHash,
                                          byte[] sealedDeclarationDocument, Instant lastModifiedAt) {
        RegistryRecord record = new RegistryRecord(id, entryType, particulars, principal, policyAreas, areaOfInterest,
                draftActs, status, registrationNumber, deregistrationType, accountId);
        record.sealedDeclarationHash = sealedDeclarationHash;
        record.sealedDeclarationDocument = sealedDeclarationDocument;
        record.lastModifiedAt = lastModifiedAt;
        return record;
    }

    /** Само за адаптера за персистентност — датите на вписване/заличаване (V56). */
    public RegistryRecord withLifecycle(Instant registeredAt, Instant deregisteredAt, String deregistrationReason) {
        this.registeredAt = registeredAt;
        this.deregisteredAt = deregisteredAt;
        this.deregistrationReason = deregistrationReason;
        return this;
    }

    /** Поставяне в проверка при вписване чрез упълномощено лице (чл. 7, ал. 1 от Наредбата) —
     * от DRAFT (обичайният път: декларацията през AUTHORIZED_PERSON завършва подаването и
     * веднага я праща на проверка), директно от SUBMITTED, или от CORRECTIONS_REQUESTED
     * (представителят е отстранил нередовностите и е подал наново коригирана декларация/
     * пълномощно — чл. 7, ал. 2 от Наредбата, връща се на длъжностното лице за нов преглед). */
    public RegistrationUnderReview markUnderReview(Actor actor) {
        requireStatus(RegistrationStatus.DRAFT, RegistrationStatus.SUBMITTED,
                RegistrationStatus.CORRECTIONS_REQUESTED);
        this.status = RegistrationStatus.UNDER_REVIEW;
        return new RegistrationUnderReview(UUID.randomUUID(), id, Instant.now(), actor);
    }

    /** Указания за отстраняване на нередовности (чл. 7, ал. 2 от Наредбата). */
    public CorrectionsRequested requestCorrections(String instructions, Actor actor) {
        requireStatus(RegistrationStatus.UNDER_REVIEW);
        if (instructions == null || instructions.isBlank()) {
            throw new DomainException("Въведете указания за отстраняване на нередовностите.");
        }
        this.status = RegistrationStatus.CORRECTIONS_REQUESTED;
        return new CorrectionsRequested(UUID.randomUUID(), id, Instant.now(), actor, instructions);
    }

    /**
     * Вписване и публикуване (чл. 6, ал. 3 от Наредбата — самообслужване без одобрение,
     * освен при вписване чрез упълномощено лице, минало проверка).
     */
    public RegistryRecordRegistered register(RegistrationNumber registrationNumber, Actor actor) {
        requireStatus(RegistrationStatus.DRAFT, RegistrationStatus.SUBMITTED, RegistrationStatus.UNDER_REVIEW,
                RegistrationStatus.CORRECTIONS_REQUESTED);
        this.status = RegistrationStatus.REGISTERED;
        this.registrationNumber = Objects.requireNonNull(registrationNumber, "registrationNumber");
        this.registeredAt = Instant.now();
        return new RegistryRecordRegistered(UUID.randomUUID(), id, registeredAt, actor, registrationNumber);
    }

    /** Автоматично заличаване на заявените данни при неизпълнение на указанията в срок (чл. 7, ал. 3). */
    public SubmissionDataDeleted deleteSubmissionData(String reason, Actor actor) {
        requireStatus(RegistrationStatus.CORRECTIONS_REQUESTED);
        this.status = RegistrationStatus.SUBMISSION_DATA_DELETED;
        return new SubmissionDataDeleted(UUID.randomUUID(), id, Instant.now(), actor, reason);
    }

    /**
     * Промяна във вписаните обстоятелства (чл. 5, ал. 8 от Наредбата) — обхваща и
     * декларираните сфери на дейност/област на интерес (spec: cardinality 1..* и за двете),
     * плюс возложителя ({@code newPrincipal}) — трябва да остане същият субект (същия вид И
     * идентификатор), само редактируемите му полета могат да се сменят — заключването им е
     * грижа на извикващия, виж {@code RegistryRecordController.applyChange}.
     *
     * <p>Допуска се и при указани нередовности (чл. 7, ал. 2), за да могат да бъдат отстранени —
     * декларацията тогава се генерира наново (виж {@code DeclarationPreviewService#isStale}, М02).
     */
    public ParticularsChanged changeParticulars(Particulars newParticulars, Optional<Principal> newPrincipal,
                                                 List<String> newPolicyAreas, List<String> newAreaOfInterest, Actor actor) {
        requireStatus(RegistrationStatus.REGISTERED, RegistrationStatus.CORRECTIONS_REQUESTED);
        if (newParticulars.entryType() != this.entryType) {
            throw new DomainException("Не може да се смени видът на партидата (%s) чрез промяна на обстоятелства"
                    .formatted(this.entryType));
        }
        Optional<Principal> currentPrincipal = principal();
        if (currentPrincipal.isPresent() != newPrincipal.isPresent()
                || (currentPrincipal.isPresent() && (currentPrincipal.get().getClass() != newPrincipal.get().getClass()
                        || !principalIdentifier(currentPrincipal.get()).equals(principalIdentifier(newPrincipal.get()))))) {
            throw new DomainException("Не може да се добавя/премахва/сменя видът или самоличността на възложителя "
                    + "чрез промяна на обстоятелства.");
        }
        this.particulars = newParticulars;
        this.principal = newPrincipal.orElse(null);
        this.policyAreas = requireNonEmpty(newPolicyAreas, "policyAreas");
        this.areaOfInterest = requireNonEmpty(newAreaOfInterest, "areaOfInterest");
        return new ParticularsChanged(UUID.randomUUID(), id, Instant.now(), actor);
    }

    /** Идентификаторът, по който два {@link Principal} обекта се смятат за "същия субект" —
     * ЕГН/ЛНЧ за ФЛ, ЕИК/БУЛСТАТ за ЮЛ. Ползва се само за сравнение при {@link #changeParticulars},
     * не за истинска самоличностна проверка (виж {@link #isAccessibleBy}). */
    private static String principalIdentifier(Principal principal) {
        return switch (principal) {
            case NaturalPersonPrincipal np -> np.person().identifier();
            case LegalEntityPrincipal lp -> lp.identity().identifier();
        };
    }

    /**
     * Добавяне на нови проекти на актове по чл. 3, ал. 1 ЗППИ към вече вписана партида —
     * self-service, извън първоначалната регистрация (напр. лобистът започва работа по нов
     * проект след вписването си). Само добавя към списъка, не премахва/презаписва вече
     * декларираните при регистрацията записи.
     */
    public DraftActsAdded addDraftActs(List<DraftActReference> newDraftActs, Actor actor) {
        requireStatus(RegistrationStatus.REGISTERED);
        List<DraftActReference> additions = newDraftActs == null ? List.of() : List.copyOf(newDraftActs);
        if (additions.isEmpty()) {
            throw new DomainException("Добавете поне един нов проект на акт.");
        }
        List<DraftActReference> merged = new ArrayList<>(this.draftActs);
        merged.addAll(additions);
        this.draftActs = List.copyOf(merged);
        return new DraftActsAdded(UUID.randomUUID(), id, Instant.now(), actor, additions);
    }

    /** Партидата е подпечатана с институционалния електронен печат — хешът на точно
     * подпечатания PDF (какъвто потребителят изтегля за подписване) се пази за сравнение
     * при последващо качване на подписаната декларация (виж
     * docs/superpowers/specs/2026-08-21-declaration-signing-verification-design.md). */
    public DeclarationSealed sealDeclaration(String hash, Actor actor) {
        // Единственият мутиращ команден метод преди този без requireStatus guard (виж
        // код ревюто от 2026-09-05) — същите статуси, позволени за self-service register()
        // по-долу, защото подпечатването на декларацията е стъпка ПРЕДИ финализиране.
        requireStatus(RegistrationStatus.DRAFT, RegistrationStatus.SUBMITTED, RegistrationStatus.UNDER_REVIEW,
                RegistrationStatus.CORRECTIONS_REQUESTED);
        this.sealedDeclarationHash = Objects.requireNonNull(hash, "hash");
        return new DeclarationSealed(UUID.randomUUID(), id, Instant.now(), actor);
    }

    /** Огледално на {@link #sealDeclaration(String, Actor)}, плюс самия PDF — за да може той
     * да се сервира обратно при следващо сваляне вместо да се генерира наново всеки път. */
    public DeclarationSealed sealDeclaration(String hash, byte[] document, Actor actor) {
        DeclarationSealed event = sealDeclaration(hash, actor);
        this.sealedDeclarationDocument = Objects.requireNonNull(document, "document");
        return event;
    }

    /** Заличаване по заявление на РИ (чл. 16, ал. 1 ЗППИ; чл. 8, ал. 1 от Наредбата) — само
     * последната стъпка: проверките П1/П2, подписаното заявление и евентуалната проверка от
     * длъжностно лице са в М02 ({@code DeregistrationRequestService}, docs/deregistration.md). */
    public RegistryRecordDeregistered deregisterByRequest(Actor actor) {
        return deregister(DeregistrationType.BY_REQUEST, "По заявление на представителя на интереси", actor);
    }

    /** Служебно заличаване (чл. 8, ал. 2–3 от Наредбата). */
    public RegistryRecordDeregistered deregisterOfficially(String reason, Actor actor) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("Въведете основание за служебното заличаване.");
        }
        return deregister(DeregistrationType.OFFICIAL, reason, actor);
    }

    private RegistryRecordDeregistered deregister(DeregistrationType type, String reason, Actor actor) {
        requireStatus(RegistrationStatus.REGISTERED);
        this.status = RegistrationStatus.DEREGISTERED;
        this.deregistrationType = type;
        this.deregisteredAt = Instant.now();
        this.deregistrationReason = reason;
        return new RegistryRecordDeregistered(UUID.randomUUID(), id, deregisteredAt, actor, type, reason);
    }

    /** Вписана ли е партидата към дадена дата (Europe/Sofia) — между деня на вписване и деня
     * преди заличаването. Партида без дата на вписване (неизвестна) се приема за вписана. */
    public boolean wasRegisteredOn(java.time.LocalDate date) {
        if (registrationNumber == null) {
            return false;
        }
        ZoneId sofia = ZoneId.of("Europe/Sofia");
        if (registeredAt != null && date.isBefore(registeredAt.atZone(sofia).toLocalDate())) {
            return false;
        }
        return deregisteredAt == null || date.isBefore(deregisteredAt.atZone(sofia).toLocalDate());
    }

    private void requireStatus(RegistrationStatus... allowed) {
        Set<RegistrationStatus> allowedSet = EnumSet.noneOf(RegistrationStatus.class);
        allowedSet.addAll(java.util.List.of(allowed));
        if (!allowedSet.contains(status)) {
            throw new DomainException("Действието не е възможно в текущия статус на партидата.");
        }
    }

    public RegistryIdentifier id() { return id; }
    public EntryType entryType() { return entryType; }
    public Particulars particulars() { return particulars; }
    public Optional<Principal> principal() { return Optional.ofNullable(principal); }
    public List<String> policyAreas() { return policyAreas; }
    public List<String> areaOfInterest() { return areaOfInterest; }
    public List<DraftActReference> draftActs() { return draftActs; }
    public RegistrationStatus status() { return status; }
    public Optional<RegistrationNumber> registrationNumber() { return Optional.ofNullable(registrationNumber); }
    public Optional<DeregistrationType> deregistrationType() { return Optional.ofNullable(deregistrationType); }
    public Optional<UUID> accountId() { return Optional.ofNullable(accountId); }
    public Optional<String> sealedDeclarationHash() { return Optional.ofNullable(sealedDeclarationHash); }
    public Optional<byte[]> sealedDeclarationDocument() { return Optional.ofNullable(sealedDeclarationDocument); }
    public Instant lastModifiedAt() { return lastModifiedAt; }
    public Optional<Instant> registeredAt() { return Optional.ofNullable(registeredAt); }
    public Optional<Instant> deregisteredAt() { return Optional.ofNullable(deregisteredAt); }
    public Optional<String> deregistrationReason() { return Optional.ofNullable(deregistrationReason); }

    /**
     * Достъпна ли е партидата за self-service действия от този потребител — или защото
     * акаунтът му е подал вписването ({@code accountId}), или защото ЕГН/ЛНЧ-то му съвпада
     * (по стойност И тип) със Самоличност (ФЛ) или с представител (ЮЛ) на партидата (виж
     * docs/superpowers/specs/2026-08-20-identity-based-registry-access-design.md, §1-2.1).
     * Замества трите копирани accountId-само проверки в М01/М02/М06.
     */
    public boolean isAccessibleBy(UUID callerAccountId, String callerPersonIdentifier) {
        if (accountId != null && accountId.equals(callerAccountId)) {
            return true;
        }
        return matchesIdentity(callerPersonIdentifier);
    }

    private boolean matchesIdentity(String callerPersonIdentifier) {
        String type = BgNationalIdentifiers.typeIdCodeOf(callerPersonIdentifier);
        if (type == null) {
            return false;
        }
        if (particulars instanceof NaturalPersonParticulars np) {
            return matchesPerson(np.person(), type, callerPersonIdentifier);
        }
        if (particulars instanceof LegalEntityParticulars lp) {
            return lp.representatives().stream().anyMatch(p -> matchesPerson(p, type, callerPersonIdentifier));
        }
        return false;
    }

    private static boolean matchesPerson(Person person, String type, String identifier) {
        return person.identifierType().equals(type) && person.identifier().equals(identifier);
    }

    /** Резултат от {@link #submit}: новата партида + първото ѝ журнално събитие. */
    public record Submission(RegistryRecord record, RegistryRecordSubmitted event) {
    }
}
