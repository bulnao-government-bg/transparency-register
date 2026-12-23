package bg.bulnao.trbg.m01.adapter.in.web;

import java.util.Objects;
import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.AddDraftActs;
import bg.bulnao.trbg.m01.port.in.ChangeParticulars;
import bg.bulnao.trbg.m01.port.in.DiscardDraftRegistration;
import bg.bulnao.trbg.m01.port.in.FindMyRegistryRecords;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m01.port.in.SubmitRegistration;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * REST адаптер за М01 (вписването по чл. 15 ЗППИ; чл. 5–6 от Наредбата) —
 * полетата на заявките следват буквално спецификацията на "Lobbyist" обекта
 * (ekranRegistyr.xlsx, лист "form"): вижте domain пакета (М01) за
 * съответствието поле-по-поле и обосновката на всяко структурно решение.
 * Извършителят идва от Spring Security контекста ({@link CurrentActor}) —
 * виж SecurityConfig в trbg-app за ролевите правила.
 *
 * <p>Self-service ендпойнтите за собственика на партидата ({@code /mine},
 * {@code PUT .../particulars}, {@code POST .../draft-acts}) допълнително
 * проверяват {@link RegistryRecord#isAccessibleBy} (accountId ИЛИ
 * самоличностно съвпадение) ({@link #requireAccess}) — SecurityConfig ги
 * ограничава само до EXTERNAL_SELF_SERVICE_ROLES, но самата собственост върху
 * КОНКРЕТНАТА партида се проверява тук.
 *
 * <p>{@code GET .../draft-acts} е самостоятелен read-only ендпойнт (не
 * self-service, не изисква собственост) — захранва picker-а за обвързване
 * на срещи (М04) с вече декларирани проекти на актове, вместо свободен текст
 * (виж {@code CALENDAR_USER} в trbg-web-public/NewMeetingPage.jsx). Покрит е
 * от общото {@code /api/v1/registry-records/*} → {@code authenticated()}
 * правило в SecurityConfig — данните вече са публично видими през
 * публичната справка/законодателния отпечатък (М06/М07), затова достъпът за
 * всеки логнат потребител не е нов вид разкриване.
 */
@RestController
@RequestMapping("/api/v1/registry-records")
class RegistryRecordController {

    private final SubmitRegistration submitRegistration;
    private final FindRegistryRecord findRegistryRecord;
    private final FindMyRegistryRecords findMyRegistryRecords;
    private final ChangeParticulars changeParticularsUseCase;
    private final AddDraftActs addDraftActsUseCase;
    private final DiscardDraftRegistration discardDraftRegistrationUseCase;

    RegistryRecordController(SubmitRegistration submitRegistration,
                              FindRegistryRecord findRegistryRecord, FindMyRegistryRecords findMyRegistryRecords,
                              ChangeParticulars changeParticularsUseCase, AddDraftActs addDraftActsUseCase,
                              DiscardDraftRegistration discardDraftRegistrationUseCase) {
        this.submitRegistration = submitRegistration;
        this.findRegistryRecord = findRegistryRecord;
        this.findMyRegistryRecords = findMyRegistryRecords;
        this.changeParticularsUseCase = changeParticularsUseCase;
        this.addDraftActsUseCase = addDraftActsUseCase;
        this.discardDraftRegistrationUseCase = discardDraftRegistrationUseCase;
    }

    @PostMapping("/natural-persons")
    ResponseEntity<IdResponse> submitNaturalPerson(@Valid @RequestBody SubmitNaturalPersonRequest request) {
        NaturalPersonParticulars particulars = new NaturalPersonParticulars(
                request.person().toDomain(), request.email(), request.mobilePhone(),
                Optional.ofNullable(request.numPersons()));

        RegistryIdentifier id = submitRegistration.submit(
                EntryType.NATURAL_PERSON, particulars, toPrincipal(request.principal()),
                request.policyAreas(), request.areaOfInterest(), toDraftActs(request.draftActs()),
                CurrentActor.currentAccountId(), CurrentActor.require());
        return ResponseEntity.ok(new IdResponse(id.toString()));
    }

    @PostMapping("/legal-entities")
    ResponseEntity<IdResponse> submitLegalEntity(@Valid @RequestBody SubmitLegalEntityRequest request) {
        LegalEntityParticulars particulars = new LegalEntityParticulars(
                request.identity().toDomain(),
                request.representatives().stream().map(RepresentativeRequest::toDomain).toList(),
                request.email(), request.mobilePhone(), request.numPersons());

        RegistryIdentifier id = submitRegistration.submit(
                EntryType.LEGAL_ENTITY, particulars, toPrincipal(request.principal()),
                request.policyAreas(), request.areaOfInterest(), toDraftActs(request.draftActs()),
                CurrentActor.currentAccountId(), CurrentActor.require());
        return ResponseEntity.ok(new IdResponse(id.toString()));
    }

    // Умишлено НЯМА self-service "/{id}/register": вписването (DRAFT -> REGISTERED) става само през
    // DeclarationService#submit (подписана декларация + КЕП + RegiX) или ReviewController#approve (М03,
    // служебен преглед) — иначе външна роля би публикувала партида без декларация/преглед (чл. 6-7 Н-1).

    /** Собственически детайл на партида — не е публичен изглед; носи ЕГН/ЛНЧ,
     * email, телефон. Собствеността се проверява като при всеки друг
     * self-service метод в този контролер ({@link #loadAccessibleOrThrow}). */
    @GetMapping("/{id}")
    ResponseEntity<RegistryRecordResponse> findById(@PathVariable String id) {
        RegistryRecord record = loadAccessibleOrThrow(RegistryIdentifier.of(id));
        return ResponseEntity.ok(toResponse(record));
    }

    /** "Моите регистрации" — партидите, собственост на текущия акаунт или достъпни чрез самоличностно съвпадение. */
    @GetMapping("/mine")
    ResponseEntity<List<RegistryRecordSummaryResponse>> findMine() {
        UUID accountId = CurrentActor.currentAccountId();
        List<RegistryRecordSummaryResponse> records = findMyRegistryRecords
                .findAccessibleBy(accountId, CurrentActor.currentPersonIdentifier())
                .stream()
                .map(r -> toSummary(r, accountId))
                .toList();
        return ResponseEntity.ok(records);
    }

    /**
     * Всички декларирани проекти на актове от вписани (REGISTERED) партиди,
     * сплескани в един списък — за picker-а на CALENDAR_USER при вписване на
     * среща (М04), вместо свободен текст на сигнатура/номер на консултация.
     */
    @GetMapping("/draft-acts")
    ResponseEntity<List<DeclaredDraftActResponse>> declaredDraftActs() {
        List<DeclaredDraftActResponse> result = findRegistryRecord.findByStatus(RegistrationStatus.REGISTERED).stream()
                .flatMap(r -> r.draftActs().stream().map(d -> toDeclaredDraftAct(r, d)))
                .toList();
        return ResponseEntity.ok(result);
    }

    /**
     * "Промяна на обстоятелства" (чл. 5, ал. 8 от Наредбата) — тясно самообслужване. Кое поле
     * реално се пипа зависи от това дали РегиX може да го потвърди — не от волята на заявителя
     * (виж {@link Person#hasVerifiableIdentifier()}/{@link #applyChange}):
     * <ul>
     *   <li>име на ФЛ (представител на интереси, возложител, или ръчно въведен представител на
     *       ЮЛ) — заключено при ЕГН/ЛНЧ (ГРАО го потвърждава), редактируемо при друг тип
     *       идентификатор (няма кой друг да го поправи);</li>
     *   <li>наименование/правна форма на ЮЛ (представител на интереси или возложител) —
     *       заключено при регистрация в България (ТР/БУЛСТАТ го потвърждава — виж и
     *       {@code DeclarationService#requireLivingSubjects} за връзката с представителите),
     *       редактируемо при чужда регистрация;</li>
     *   <li>ръчно въведен представител на ЮЛ с идентификатор тип "друг" — може да се премахне
     *       (не и добавя нов, не и смени идентификатор); законните (ТР/БУЛСТАТ) представители
     *       никога не се пипат тук — поддържат се служебно от М03 равнението.</li>
     * </ul>
     */
    @PutMapping("/{id}/particulars")
    ResponseEntity<Void> updateParticulars(@PathVariable String id, @Valid @RequestBody ChangeParticularsRequest request) {
        RegistryIdentifier recordId = RegistryIdentifier.of(id);
        RegistryRecord record = loadAccessibleOrThrow(recordId);
        Particulars updated = applyChange(record.particulars(), request);
        Optional<Principal> updatedPrincipal = applyPrincipalChange(record.principal(), request.principal());
        changeParticularsUseCase.changeParticulars(recordId, updated, updatedPrincipal,
                request.policyAreas(), request.areaOfInterest(), CurrentActor.require(), null);
        return ResponseEntity.noContent().build();
    }

    /** Добавяне на нови проекти на актове по чл. 3, ал. 1 ЗППИ към вече вписана партида. */
    @PostMapping("/{id}/draft-acts")
    ResponseEntity<Void> addDraftActs(@PathVariable String id, @Valid @RequestBody AddDraftActsRequest request) {
        RegistryIdentifier recordId = RegistryIdentifier.of(id);
        loadAccessibleOrThrow(recordId);
        addDraftActsUseCase.addDraftActs(recordId, toDraftActs(request.draftActs()), CurrentActor.require());
        return ResponseEntity.noContent().build();
    }

    /** Подателят зарязва своя недовършена чернова (DRAFT). Различно от заявлението за заличаване
     * на вписана партида (М02, docs/deregistration.md) — черновата просто изчезва, без журнален запис. */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> discardDraft(@PathVariable String id) {
        RegistryIdentifier recordId = RegistryIdentifier.of(id);
        loadAccessibleOrThrow(recordId);
        discardDraftRegistrationUseCase.discardDraft(recordId, CurrentActor.require());
        return ResponseEntity.noContent().build();
    }

    private RegistryRecord loadAccessibleOrThrow(RegistryIdentifier id) {
        RegistryRecord record = findRegistryRecord.findById(id)
                .orElseThrow(() -> new DomainException("Няма партида с идентификатор " + id));
        requireAccess(record);
        return record;
    }

    /** Собственик на партидата ИЛИ вътрешна (служебна) роля — back-office
     * прегледът/одитният журнал показват детайли на партиди, които служителят
     * не притежава (виж {@code trbg-web-backoffice} ReviewQueuePage/NotificationsPage,
     * и {@code SecurityConfig.INTERNAL_ROLES} в trbg-app, огледално тук през
     * споделения {@code kernel.Actor.Role}, за да не се въвежда зависимост
     * към m08 domain класове). */
    private void requireAccess(RegistryRecord record) {
        Actor.Role role = CurrentActor.require().role();
        if (role == Actor.Role.AUDIT_OFFICE_OFFICIAL || role == Actor.Role.ADMINISTRATOR) {
            return;
        }
        if (!record.isAccessibleBy(CurrentActor.currentAccountId(), CurrentActor.currentPersonIdentifier())) {
            throw new DomainException("Нямате права върху тази партида.");
        }
    }

    private static Particulars applyChange(Particulars current, ChangeParticularsRequest request) {
        if (current instanceof NaturalPersonParticulars np) {
            Person updatedPerson = updatePersonName(np.person(), request.givenName(), request.middleName(), request.familyName());
            // Пропуснато numPersons пази старата стойност — огледално на ЮЛ клона по-долу,
            // не се презаписва тихо с празно (виж код ревюто от 2026-09-05).
            Optional<Integer> numPersons = request.numPersons() != null
                    ? Optional.of(request.numPersons()) : np.numPersons();
            return new NaturalPersonParticulars(updatedPerson, request.email(), request.mobilePhone(), numPersons);
        }
        LegalEntityParticulars lp = (LegalEntityParticulars) current;
        int numPersons = request.numPersons() != null ? request.numPersons() : lp.numPersons();
        EntityIdentity updatedIdentity = updateEntityIdentity(lp.identity(), request.companyName());
        List<Person> updatedRepresentatives = updateRepresentatives(lp.representatives(), request.representatives());
        return new LegalEntityParticulars(updatedIdentity, updatedRepresentatives, request.email(),
                request.mobilePhone(), numPersons);
    }

    /** Заключено (връща непроменено), ако {@code current} носи ЕГН/ЛНЧ — виж
     * {@link Person#hasVerifiableIdentifier()} и класовия javadoc на {@link #updateParticulars}. */
    private static Person updatePersonName(Person current, String givenName, String middleName, String familyName) {
        if (current.hasVerifiableIdentifier()) {
            return current;
        }
        if (givenName == null || givenName.isBlank() || familyName == null || familyName.isBlank()) {
            throw new DomainException("Собствено име и фамилия са задължителни.");
        }
        return new Person(current.identifierType(), current.identifier(), givenName,
                Optional.ofNullable(middleName), familyName, current.source());
    }

    /** Заключено (връща непроменено) при регистрация в България — ТР/БУЛСТАТ го потвърждава. */
    private static EntityIdentity updateEntityIdentity(EntityIdentity current, String companyName) {
        if ("BG".equalsIgnoreCase(current.registrationCountry())) {
            return current;
        }
        if (companyName == null || companyName.isBlank()) {
            throw new DomainException("Наименованието (с правната форма) е задължително.");
        }
        return new EntityIdentity(current.registrationCountry(), current.registeringAuthorityName(),
                current.identifier(), companyName);
    }

    /** Само ръчно въведени представители с непотвърждаем идентификатор ("друг" тип) се пипат
     * тук — законните (ТР/БУЛСТАТ отговор) представители и ръчно въведените с ЕГН/ЛНЧ остават
     * непроменени, независимо какво е поискано. Представител, отсъстващ от {@code requested},
     * се смята за премахнат — нов идентификатор в {@code requested} е грешка (тук не се добавят
     * нови представители, само се редактира името на съществуващ или се премахва). */
    static List<Person> updateRepresentatives(List<Person> current, List<RepresentativeEditRequest> requested) {
        List<RepresentativeEditRequest> edits = new java.util.ArrayList<>(
                requested == null ? List.<RepresentativeEditRequest>of() : requested);
        // За "друг" идентификаторът е датата на раждане и не е уникален — без предишните имена не се гадае.
        if (edits.stream().anyMatch(e -> e.original() == null && current.stream()
                .filter(rep -> isEditable(rep) && rep.identifier().equals(e.identifier())).count() > 1)) {
            throw new DomainException("Има няколко представители с еднаква дата на раждане. Презаредете страницата и опитайте отново.");
        }
        List<Person> result = new java.util.ArrayList<>();
        for (Person rep : current) {
            if (isEditable(rep)) {
                RepresentativeEditRequest edit = edits.stream().filter(e -> e.targets(rep)).findFirst().orElse(null);
                edits.remove(edit);
                if (edit == null) {
                    continue; // отсъства от заявката => премахнат
                }
                if (edit.givenName() == null || edit.givenName().isBlank()
                        || edit.familyName() == null || edit.familyName().isBlank()) {
                    throw new DomainException("Собствено име и фамилия са задължителни за представителя.");
                }
                result.add(new Person(rep.identifierType(), rep.identifier(), edit.givenName(),
                        Optional.ofNullable(edit.middleName()), edit.familyName(), rep.source()));
            } else {
                result.add(rep); // заключен — не се пипа тук
            }
        }
        if (!edits.isEmpty()) {
            throw new DomainException("Представител с идентификатор " + edits.get(0).identifier()
                    + " не може да се редактира през този ендпойнт.");
        }
        return result;
    }

    private static boolean isEditable(Person rep) {
        return rep.isManuallyEntered() && !rep.hasVerifiableIdentifier();
    }

    /** Липсва {@code request} (фронтендът не изпраща промяна за возложителя) или самата партида
     * няма возложител — пази непроменен. Иначе прилага същите заключвания като за главния субект. */
    private static Optional<Principal> applyPrincipalChange(Optional<Principal> current, PrincipalEditRequest request) {
        if (current.isEmpty() || request == null) {
            return current;
        }
        return Optional.of(switch (current.get()) {
            case NaturalPersonPrincipal np ->
                    new NaturalPersonPrincipal(updatePersonName(np.person(), request.givenName(), request.middleName(), request.familyName()));
            case LegalEntityPrincipal lp -> new LegalEntityPrincipal(updateEntityIdentity(lp.identity(), request.companyName()));
        });
    }

    private RegistryRecordResponse toResponse(RegistryRecord r) {
        PersonResponse person = null;
        EntityIdentityResponse identity = null;
        List<PersonResponse> representatives = List.of();
        String email = null;
        String mobilePhone = null;
        Integer numPersons = null;
        if (r.particulars() instanceof NaturalPersonParticulars np) {
            person = PersonResponse.from(np.person());
            email = np.email();
            mobilePhone = np.mobilePhone();
            numPersons = np.numPersons().orElse(null);
        } else if (r.particulars() instanceof LegalEntityParticulars lp) {
            identity = EntityIdentityResponse.from(lp.identity());
            representatives = lp.representatives().stream().map(PersonResponse::from).toList();
            email = lp.email();
            mobilePhone = lp.mobilePhone();
            numPersons = lp.numPersons();
        }
        List<DraftActResponse> draftActs = r.draftActs().stream().map(DraftActResponse::from).toList();
        return new RegistryRecordResponse(
                r.id().toString(), r.entryType().name(), r.status().name(),
                r.registrationNumber().map(RegistrationNumber::value).orElse(null),
                person, identity, representatives, email, mobilePhone, numPersons,
                r.policyAreas(), r.areaOfInterest(), draftActs,
                r.registeredAt().map(Instant::toString).orElse(null),
                r.deregisteredAt().map(Instant::toString).orElse(null),
                r.principal().map(PrincipalResponse::from).orElse(null));
    }

    private RegistryRecordSummaryResponse toSummary(RegistryRecord r, UUID accountId) {
        return new RegistryRecordSummaryResponse(r.id().toString(), r.entryType().name(), r.status().name(),
                r.registrationNumber().map(RegistrationNumber::value).orElse(null), displayName(r),
                relationship(r, accountId));
    }

    /** "OWNER" — accountId собственост ИЛИ ФЛ самоличностно съвпадение (буквално си е
     * Вашата партида, без значение кой акаунт технически я е подал). "REPRESENTATIVE" —
     * ЮЛ партида, достигната само чрез съвпадение с представител (не accountId, не Самоличност). */
    private static String relationship(RegistryRecord r, UUID accountId) {
        boolean ownsByAccount = r.accountId().isPresent() && r.accountId().get().equals(accountId);
        if (ownsByAccount || r.particulars() instanceof NaturalPersonParticulars) {
            return "OWNER";
        }
        return "REPRESENTATIVE";
    }

    private static DeclaredDraftActResponse toDeclaredDraftAct(RegistryRecord r, DraftActReference d) {
        return new DeclaredDraftActResponse(
                r.id().toString(), r.registrationNumber().map(RegistrationNumber::value).orElse(null),
                displayName(r), d.actType(), d.actId().orElse(null), d.actLink().orElse(null), d.actDescription());
    }

    private static String displayName(RegistryRecord r) {
        if (r.particulars() instanceof NaturalPersonParticulars np) {
            return (np.person().givenName() + " " + np.person().familyName()).trim();
        } else if (r.particulars() instanceof LegalEntityParticulars lp) {
            return lp.identity().companyName();
        }
        return "";
    }

    private static Optional<Principal> toPrincipal(PrincipalRequest request) {
        if (request == null) {
            return Optional.empty(); // declPayFree = FREE
        }
        return Optional.of(switch (request.type()) {
            case "NP" -> new NaturalPersonPrincipal(requireField(request.naturalPerson(), "naturalPerson").toDomain());
            case "LP" -> new LegalEntityPrincipal(requireField(request.legalPerson(), "legalPerson").toDomain());
            default -> throw new IllegalArgumentException("Непознат тип на възложител: " + request.type());
        });
    }

    private static <T> T requireField(T value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException("Липсва задължителното поле \"" + fieldName + "\" за възложителя.");
        }
        return value;
    }

    private static List<DraftActReference> toDraftActs(List<DraftActRequest> requests) {
        return requests == null ? List.of() : requests.stream().map(DraftActRequest::toDomain).toList();
    }

    // --- Вложени стойностни DTO-та, огледални на m01.domain.Person/EntityIdentity/DraftActReference ---
    //
    // Bean validation анотациите тук пресъздават буквално min/max/chars/R-C-O колоните от
    // ekranRegistyr.xlsx, лист "form" (виж docs/ekranRegistyr.xlsx) — не са добавени на домейн
    // ниво (Person/EntityIdentity/... record-ите в m01.domain), защото домейнът съзнателно остава
    // framework-агностичен и пази само структурни (non-null/non-empty) инварианти; форматните
    // ограничения принадлежат на REST границата. Изключение от "буквално": полето "phone" в
    // спецификацията е "max=15, chars=n" (препоръчан MSISDN формат), но фронтендът засега приема
    // свободен текст без input mask (виж trbg-web-public SelfRegistrationPage/ChangeParticularsPage)
    // — затова тук е само @NotBlank + разумен @Size(max=20), без строг numeric-only pattern, за да
    // не отхвърляме реални потребителски въведения преди да има input mask на фронтенда.

    /**
     * Физическо лице, идентифицирано САМОСТОЯТЕЛНО в "Lobbyist" (представителят на интереси,
     * когато е ФЛ, или възложителят при declPayFree=PAY) — spec поле "identifier" (не
     * "reprIdentifier"): {@code min=10, max=10} (ЕГН/ЛНЧ/дата на раждане YYYY-MM-DD, и трите
     * с точно 10 символа). За представители на юридическо лице виж {@link RepresentativeRequest}.
     */
    @ValidNationalId
    record PersonRequest(
            @NotBlank String identifierType,
            @NotBlank @Size(min = 10, max = 10) String identifier,
            @NotBlank @Size(max = 255) String givenName,
            @Size(max = 255) String middleName,
            @NotBlank @Size(max = 255) String familyName) implements NationalIdBearing {
        Person toDomain() {
            return new Person(canonicalType(identifierType), identifier, givenName, Optional.ofNullable(middleName),
                    familyName);
        }
    }

    /**
     * Представител/упълномощено лице на юридическо лице — spec поле "reprIdentifier"
     * (различно от самостоятелния "identifier" на {@link PersonRequest}): {@code max=255},
     * без изискване за точно 10 символа (spec, лист "form", ред "Representatives" &gt; "Identifier").
     */
    @ValidNationalId
    record RepresentativeRequest(
            @NotBlank @Size(max = 255) String identifierType,
            @NotBlank @Size(max = 255) String identifier,
            @NotBlank @Size(max = 255) String givenName,
            @Size(max = 255) String middleName,
            @NotBlank @Size(max = 255) String familyName,
            @Pattern(regexp = "REGIX|MANUAL", message = "трябва да е REGIX или MANUAL") String source)
            implements NationalIdBearing {
        Person toDomain() {
            return new Person(canonicalType(identifierType), identifier, givenName, Optional.ofNullable(middleName),
                    familyName, Optional.ofNullable(source));
        }
    }

    /** Непознат вид вече е отхвърлен от {@link ValidNationalId} — тук само се уеднаквява изписването. */
    private static String canonicalType(String identifierType) {
        return Objects.requireNonNullElse(BgNationalIdentifiers.canonicalTypeId(identifierType), identifierType);
    }

    @ValidBulstat
    record EntityIdentityRequest(
            @NotBlank String registrationCountry,
            @NotBlank @Size(max = 255) String registeringAuthorityName,
            @NotBlank @Size(max = 13) String identifier,
            @NotBlank @Size(max = 255) String companyName) {
        EntityIdentity toDomain() {
            return new EntityIdentity(registrationCountry, registeringAuthorityName, identifier, companyName);
        }
    }

    @ValidActIdentifier
    record DraftActRequest(
            @NotBlank String actType,
            @Size(max = 255) String actId,
            @Size(max = 2000) String actLink,
            @NotBlank @Size(max = 4000) String actDescription) {
        DraftActReference toDomain() {
            return new DraftActReference(actType, Optional.ofNullable(actId), Optional.ofNullable(actLink),
                    actDescription, Optional.of(Instant.now()));
        }
    }

    /** {@code type}: "NP" или "LP" (номенклатура LTYPE) — определя кое от следващите две полета се ползва (CDR03). */
    record PrincipalRequest(
            @NotBlank String type,
            @Valid PersonRequest naturalPerson,
            @Valid EntityIdentityRequest legalPerson) {
    }

    // --- Заявки за вписване (полетата на "Lobbyist" извън particulars: policyAreas/areaOfInterest/draftActs/declPayFree) ---

    /** Национален формат 0XXXXXXXXX или международен E.164 +<код><номер> (8–15 цифри, вкл. чужди
     * номера) — огледално на {@code phoneMask.js} (trbg-web-public), която маскира входа в същия формат. */
    private static final String MOBILE_PHONE_PATTERN = "\\+[1-9][0-9]{7,14}|0[0-9]{9}";

    /** Всеки акт влиза в PDF-а на декларацията — таван срещу безкрайно дълъг документ. */
    private static final int MAX_DRAFT_ACTS = 100;
    private static final String TOO_MANY_DRAFT_ACTS = "Най-много " + MAX_DRAFT_ACTS + " проекта на актове наведнъж.";

    record SubmitNaturalPersonRequest(
            @NotNull @Valid PersonRequest person,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = MOBILE_PHONE_PATTERN) String mobilePhone,
            @Positive Integer numPersons,
            @NotEmpty List<String> policyAreas,
            @NotEmpty List<String> areaOfInterest,
            @NotEmpty @Size(max = MAX_DRAFT_ACTS, message = TOO_MANY_DRAFT_ACTS) List<@Valid DraftActRequest> draftActs,
            @Valid PrincipalRequest principal) {
    }

    record SubmitLegalEntityRequest(
            @NotNull @Valid EntityIdentityRequest identity,
            @NotEmpty List<@Valid RepresentativeRequest> representatives,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = MOBILE_PHONE_PATTERN) String mobilePhone,
            @Positive int numPersons,
            @NotEmpty List<String> policyAreas,
            @NotEmpty List<String> areaOfInterest,
            @NotEmpty @Size(max = MAX_DRAFT_ACTS, message = TOO_MANY_DRAFT_ACTS) List<@Valid DraftActRequest> draftActs,
            @Valid PrincipalRequest principal) {
    }

    /**
     * Заявка за "Промяна на обстоятелства" — виж {@link #applyChange}/{@link #applyPrincipalChange}
     * за точно кои полета реално се пипат (зависи от вида идентификатор/държава по регистрация,
     * не от волята на заявителя). Полета, които не важат за конкретната партида (напр.
     * {@code companyName} при ФЛ), се игнорират.
     */
    record ChangeParticularsRequest(
            @Size(max = 255) String givenName,
            @Size(max = 255) String middleName,
            @Size(max = 255) String familyName,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = MOBILE_PHONE_PATTERN) String mobilePhone,
            @Positive Integer numPersons,
            @NotEmpty List<String> policyAreas,
            @NotEmpty List<String> areaOfInterest,
            @Size(max = 255) String companyName,
            List<@Valid RepresentativeEditRequest> representatives,
            @Valid PrincipalEditRequest principal) {
    }

    /** Редакция на съществуващ ръчно въведен представител с непотвърждаем идентификатор
     * ("друг" тип) — {@code identifier} и {@code original} го сочат, останалото е новото име. Виж
     * {@link #updateRepresentatives}. */
    record RepresentativeEditRequest(
            @NotBlank String identifier,
            @Size(max = 255) String givenName,
            @Size(max = 255) String middleName,
            @Size(max = 255) String familyName,
            OriginalName original) {

        boolean targets(Person rep) {
            return rep.identifier().equals(identifier) && (original == null || original.matches(rep));
        }
    }

    /** Имената на представителя, както са били при зареждане на формата. */
    record OriginalName(String givenName, String middleName, String familyName) {

        boolean matches(Person rep) {
            return rep.givenName().equals(givenName) && rep.familyName().equals(familyName)
                    && rep.middleName().orElse("").equals(middleName == null ? "" : middleName);
        }
    }

    /** Редакция на возложителя — само полетата, приложими според вида му (име за ФЛ,
     * наименование за ЮЛ); неприложимото се игнорира. Виж {@link #applyPrincipalChange}. */
    record PrincipalEditRequest(
            @Size(max = 255) String givenName,
            @Size(max = 255) String middleName,
            @Size(max = 255) String familyName,
            @Size(max = 255) String companyName) {
    }

    record AddDraftActsRequest(@NotEmpty @Size(max = MAX_DRAFT_ACTS, message = TOO_MANY_DRAFT_ACTS) List<@Valid DraftActRequest> draftActs) {
    }

    record IdResponse(String id) {
    }

    // --- Отговори (за GET /{id} и GET /mine) — огледални "response" версии на request DTO-тата по-горе ---

    record PersonResponse(String identifierType, String identifier, String givenName,
                           String middleName, String familyName, String source) {
        static PersonResponse from(Person p) {
            return new PersonResponse(p.identifierType(), p.identifier(), p.givenName(),
                    p.middleName().orElse(null), p.familyName(), p.source().orElse(null));
        }
    }

    record EntityIdentityResponse(String registrationCountry, String registeringAuthorityName,
                                   String identifier, String companyName) {
        static EntityIdentityResponse from(EntityIdentity e) {
            return new EntityIdentityResponse(e.registrationCountry(), e.registeringAuthorityName(),
                    e.identifier(), e.companyName());
        }
    }

    record DraftActResponse(String actType, String actId, String actLink, String actDescription, String declaredAt) {
        static DraftActResponse from(DraftActReference d) {
            return new DraftActResponse(d.actType(), d.actId().orElse(null), d.actLink().orElse(null),
                    d.actDescription(), d.declaredAt().map(Instant::toString).orElse(null));
        }
    }

    record RegistryRecordResponse(String id, String entryType, String status, String registrationNumber,
                                   PersonResponse person, EntityIdentityResponse identity,
                                   List<PersonResponse> representatives, String email, String mobilePhone,
                                   Integer numPersons, List<String> policyAreas, List<String> areaOfInterest,
                                   List<DraftActResponse> draftActs, String registeredAt, String deregisteredAt,
                                   PrincipalResponse principal) {
    }

    /** {@code type}: {@code "NP"} или {@code "LP"}, огледално на {@link PrincipalRequest#type()} —
     * само едно от {@code naturalPerson}/{@code legalPerson} е попълнено. */
    record PrincipalResponse(String type, PersonResponse naturalPerson, EntityIdentityResponse legalPerson) {
        static PrincipalResponse from(Principal principal) {
            return switch (principal) {
                case NaturalPersonPrincipal np -> new PrincipalResponse("NP", PersonResponse.from(np.person()), null);
                case LegalEntityPrincipal lp -> new PrincipalResponse("LP", null, EntityIdentityResponse.from(lp.identity()));
            };
        }
    }

    /** {@code relationship}: {@code "OWNER"} или {@code "REPRESENTATIVE"} — виж {@link #relationship}. */
    record RegistryRecordSummaryResponse(String id, String entryType, String status, String registrationNumber,
                                          String displayName, String relationship) {
    }

    /** Един декларирана проект на акт, сплескан от партида — виж {@link #declaredDraftActs()}. */
    record DeclaredDraftActResponse(String registryRecordId, String registrationNumber, String representativeName,
                                     String actType, String actId, String actLink, String actDescription) {
    }
}

