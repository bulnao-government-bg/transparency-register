package bg.bulnao.trbg.m03.application;

import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m01.domain.EntityIdentity;
import bg.bulnao.trbg.m01.domain.LegalEntityParticulars;
import bg.bulnao.trbg.m01.domain.LegalEntityPrincipal;
import bg.bulnao.trbg.m01.domain.NaturalPersonParticulars;
import bg.bulnao.trbg.m01.domain.NaturalPersonPrincipal;
import bg.bulnao.trbg.m01.domain.Particulars;
import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m01.domain.Principal;
import bg.bulnao.trbg.m01.domain.RegistryRecord;
import bg.bulnao.trbg.m03.domain.ReconciliationItem;
import bg.bulnao.trbg.m03.domain.ReconciliationItem.RepresentativeChange;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.in.CheckRegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.in.CheckRegistrySubjectStatus.LegalEntityStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;

/**
 * Планиране на равнението на една вписана (REGISTERED) партида срещу първичните регистри
 * чрез М09 (чл. 5, ал. 9 от Наредбата) — САМО справки, без промени (те се прилагат по-късно
 * от {@link ReconciliationService#apply} по запазения план).
 *
 * <p>Терминален статус на главния субект или на возложителя → предложение за служебно
 * заличаване по чл. 8, ал. 2 ЗППИ с основание и източник в причината. {@code UNAVAILABLE}
 * (деградирал режим на М09) и {@code NOT_FOUND} НЕ водят до заличаване — само бележка.
 *
 * <p>За ЮЛ — предложение за нов състав на законните ({@code source="REGIX"}) представители по
 * актуалния ТР/БУЛСТАТ отговор (виж {@link #proposeRegixRepresentatives}) и препроверка за
 * жив/починал на всеки представител (законен и ръчно въведен). Починал/поставен под
 * запрещение представител НЕ заличава партидата (за разлика от возложителя) — само бележка;
 * той отпада при синхронизация, ако ТР вече не го сочи. Ръчно въведените представители
 * никога не влизат в предложението — прилагането ги взема от прясно презаредената партида.
 */
@Service
public class ReconciliationPlanner {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationPlanner.class);

    private static final Set<RegistrySubjectStatus> TERMINAL_STATUSES = EnumSet.of(
            RegistrySubjectStatus.DECEASED, RegistrySubjectStatus.INCAPACITATED,
            RegistrySubjectStatus.TERMINATED, RegistrySubjectStatus.DELETED);

    public static final String UNAVAILABLE_NOTE = "Регистърът е недостъпен — партидата не е проверена.";

    private final CheckRegistrySubjectStatus checkRegistrySubjectStatus;
    /** Пауза преди всяка справка към RegiX — единствената защита срещу натоварване при пълен
     * месечен цикъл (docs/regix-integration.md). */
    private final long regixDelayMs;

    public ReconciliationPlanner(CheckRegistrySubjectStatus checkRegistrySubjectStatus,
                                 @Value("${trbg.regix.reconcile-delay-ms:100}") long regixDelayMs) {
        this.checkRegistrySubjectStatus = checkRegistrySubjectStatus;
        this.regixDelayMs = regixDelayMs;
    }

    /** @return празно — няма нито предложение за действие, нито информация по партидата. */
    public Optional<ReconciliationItem> plan(UUID runId, RegistryRecord record, Actor actor) {
        // Exhaustive switch (не instanceof верига) — трети Particulars subtype утре чупи
        // компилацията тук, вместо тихо да пропусне партидите от служебното заличаване.
        LegalEntityStatus entityStatus = null;
        RegistrySubjectStatus subjectStatus = switch (record.particulars()) {
            case NaturalPersonParticulars natural ->
                    checkPerson(record, natural.person(), actor);
            case LegalEntityParticulars legal -> {
                entityStatus = checkEntity(record, legal.identity(), actor);
                yield entityStatus.status();
            }
        };
        if (TERMINAL_STATUSES.contains(subjectStatus)) {
            return Optional.of(deregistration(runId, record, subjectStatus));
        }
        Optional<RegistrySubjectStatus> principalStatus = record.principal()
                .map(principal -> checkPrincipal(record, principal, actor));
        if (principalStatus.filter(TERMINAL_STATUSES::contains).isPresent()) {
            return Optional.of(deregistration(runId, record, principalStatus.get()));
        }

        List<String> notes = new ArrayList<>();
        if (subjectStatus == RegistrySubjectStatus.UNAVAILABLE) {
            notes.add(UNAVAILABLE_NOTE);
        } else if (subjectStatus == RegistrySubjectStatus.NOT_FOUND) {
            notes.add("Субектът не е намерен в регистъра.");
        }
        principalStatus.ifPresent(status -> addUncheckedNote("Възложителят", status, notes));
        Optional<List<Person>> proposal = Optional.empty();
        List<RepresentativeChange> changes = List.of();
        if (record.particulars() instanceof LegalEntityParticulars legal) {
            proposal = proposeRegixRepresentatives(record, legal, entityStatus);
            List<Person> existingRegix = legal.representatives().stream().filter(p -> !p.isManuallyEntered()).toList();
            List<Person> representatives = new ArrayList<>(legal.representatives());
            if (proposal.isPresent()) {
                changes = changes(existingRegix, proposal.get(), notes);
                addManualReplacementNotes(legal, changes, notes);
                representatives = new ArrayList<>(legal.representatives().stream().filter(Person::isManuallyEntered).toList());
                representatives.addAll(proposal.get());
            }
            checkRepresentatives(record, representatives, actor, notes);
        }

        if (proposal.isEmpty() && notes.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ReconciliationItem(UUID.randomUUID(), runId, record.id(), subjectName(record.particulars()),
                record.lastModifiedAt(), Optional.empty(), proposal, changes, List.copyOf(notes),
                ReconciliationItem.Decision.PENDING, null));
    }

    private static ReconciliationItem deregistration(UUID runId, RegistryRecord record, RegistrySubjectStatus status) {
        return new ReconciliationItem(UUID.randomUUID(), runId, record.id(), subjectName(record.particulars()),
                record.lastModifiedAt(), Optional.of(reason(status)), Optional.empty(), List.of(), List.of(),
                ReconciliationItem.Decision.PENDING, null);
    }

    /** Огледално на {@code ReviewQueueService#displayName}: на ФЛ — лицето, на ЮЛ — организацията. */
    private static String subjectName(Particulars p) {
        return switch (p) {
            case NaturalPersonParticulars np -> np.person().fullName();
            case LegalEntityParticulars lp -> lp.identity().companyName();
        };
    }

    private void pause() {
        if (regixDelayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(regixDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Возложителят няма представителски списък — само жив/прекратен; мъртъв/прекратен
     * возложител ЗАЛИЧАВА партидата (декларираното възмездно представителство вече не отговаря
     * на истината, а возложителят не може да се "обнови" служебно). */
    private RegistrySubjectStatus checkPrincipal(RegistryRecord record, Principal principal, Actor actor) {
        return switch (principal) {
            case NaturalPersonPrincipal np -> checkPerson(record, np.person(), actor);
            case LegalEntityPrincipal lp -> checkEntity(record, lp.identity(), actor).status();
        };
    }

    /** RegiX покрива само български ЕИК/БУЛСТАТ — чуждо дружество не се проверява (както при
     * подаване на декларация): същият номер в ТР е друга фирма. */
    private LegalEntityStatus checkEntity(RegistryRecord record, EntityIdentity identity, Actor actor) {
        if (!"BG".equalsIgnoreCase(identity.registrationCountry())) {
            return new LegalEntityStatus(RegistrySubjectStatus.ACTIVE, false, List.of()); // found=false — без предложения
        }
        pause();
        return checkRegistrySubjectStatus.checkLegalEntity(record.id(), identity.identifier(), actor);
    }

    /** Без ЕГН/ЛНЧ (чужденец с дата на раждане) няма какво да се проверява. */
    private RegistrySubjectStatus checkPerson(RegistryRecord record, Person person, Actor actor) {
        if (!person.hasVerifiableIdentifier()) {
            return RegistrySubjectStatus.ACTIVE;
        }
        pause();
        return checkRegistrySubjectStatus.checkNaturalPerson(record.id(), person.identifier(),
                person.identifierType(), actor);
    }

    private void checkRepresentatives(RegistryRecord record, List<Person> representatives, Actor actor, List<String> notes) {
        for (Person rep : representatives) {
            RegistrySubjectStatus status = checkPerson(record, rep, actor);
            if (status == RegistrySubjectStatus.DECEASED) {
                notes.add("Представляващият " + rep.fullName() + " е починал.");
            } else if (status == RegistrySubjectStatus.INCAPACITATED) {
                notes.add("Представляващият " + rep.fullName() + " е поставен под запрещение.");
            } else {
                addUncheckedNote("Представляващият " + rep.fullName(), status, notes);
            }
        }
    }

    /** Без бележка непроверено лице изглежда като проверено и наред. */
    private static void addUncheckedNote(String who, RegistrySubjectStatus status, List<String> notes) {
        if (status == RegistrySubjectStatus.UNAVAILABLE) {
            notes.add(who + " не е проверен — регистърът е недостъпен.");
        } else if (status == RegistrySubjectStatus.NOT_FOUND) {
            notes.add(who + " не е намерен в регистъра.");
        }
    }

    /** Нов състав на законните (REGIX) представители по прясната ТР/БУЛСТАТ справка — добавя
     * новопоявилите се, маха отпадналите и опреснява имената на запазените. ТР дубликати на едно
     * лице (напр. две роли) се обединяват. Празен ТР отговор е по-вероятно грешка/лаг в регистъра,
     * отколкото "дружеството няма законен представител" (docs/regix-integration.md) — тогава
     * няма предложение, само лог.
     *
     * @return празно — без промяна (нито членство, нито имена) или без надеждни данни. */
    private Optional<List<Person>> proposeRegixRepresentatives(RegistryRecord record, LegalEntityParticulars legal,
                                                               LegalEntityStatus entityStatus) {
        if (!entityStatus.found()) {
            return Optional.empty();
        }
        // Стар запис „LNCh“ и предложеното „LNZ“ са едно и също — различното изписване не е промяна.
        List<Person> existingRegix = legal.representatives().stream().filter(p -> !p.isManuallyEntered())
                .map(p -> new Person(canonicalType(p.identifierType()), p.identifier(), p.givenName(), p.middleName(),
                        p.familyName(), p.source()))
                .toList();
        BinaryOperator<Person> keepFirstPerson = (a, b) -> a;
        Map<String, Person> existingByKey = existingRegix.stream().collect(Collectors.toMap(
                p -> syncKey(p.identifierType(), p.identifier(), p.fullName()), p -> p, keepFirstPerson));

        // Чужденците (OTHER) се запазват и с празна дата — различават се по име, не по идентификатор.
        BinaryOperator<Manager> keepFirst = (a, b) -> a;
        Map<String, Manager> currentByKey = entityStatus.representatives().stream()
                .filter(m -> m.isForeign()
                        ? m.name() != null && !m.name().fullName().isBlank() // чужденец без име не се предлага
                        : m.identifier() != null && !m.identifier().isBlank())
                .collect(Collectors.toMap(
                        m -> syncKey(m.identifierType(), m.identifier(), m.name() != null ? m.name().fullName() : ""),
                        m -> m, keepFirst, LinkedHashMap::new));

        List<Person> resultingRegix = currentByKey.entrySet().stream().map(e -> {
            Manager m = e.getValue();
            Person existing = existingByKey.get(e.getKey());
            // Празна дата от ТР не замества ръчно попълнената в партидата.
            if (m.isForeign() && (m.identifier() == null || m.identifier().isBlank())
                    && existing != null && !existing.identifier().isBlank()) {
                return existing;
            }
            return toPerson(m);
        }).toList();
        if (resultingRegix.isEmpty()) {
            log.warn("Без предложение за представители за партида {} — ТР/БУЛСТАТ върна празен списък "
                    + "представители по ЕИК {}, което би оставило партидата без нито един законен представител.",
                    record.id(), legal.identity().identifier());
            return Optional.empty();
        }
        if (Set.copyOf(resultingRegix).equals(Set.copyOf(existingRegix))) {
            return Optional.empty();
        }
        return Optional.of(resultingRegix);
    }

    /** Ръчно въведен чужденец със същото име като добавения от регистъра ще бъде заменен при прилагане
     * (виж {@code ReconciliationService}) — админът трябва да го види в прегледа. */
    private static void addManualReplacementNotes(LegalEntityParticulars legal, List<RepresentativeChange> changes,
                                                  List<String> notes) {
        Set<String> manualKeys = legal.representatives().stream()
                .filter(p -> p.isManuallyEntered() && Manager.OTHER.equalsIgnoreCase(p.identifierType()))
                .map(p -> syncKey(p.identifierType(), p.identifier(), p.fullName()))
                .collect(Collectors.toSet());
        for (RepresentativeChange c : changes) {
            if (c.kind() == RepresentativeChange.Kind.ADDED && Manager.OTHER.equalsIgnoreCase(c.identifierType())
                    && manualKeys.contains(syncKey(c.identifierType(), c.identifier(), c.fullName()))) {
                notes.add("Ръчно въведеният представляващ " + c.fullName() + " ще бъде заменен с данните от регистъра.");
            }
        }
    }

    /** Разликата между сегашните и предложените REGIX представители — по {@link #syncKey}. */
    private static List<RepresentativeChange> changes(List<Person> existing, List<Person> proposed, List<String> notes) {
        Map<String, Person> before = byKey(existing);
        Map<String, Person> after = byKey(proposed);
        List<RepresentativeChange> changes = new ArrayList<>();
        after.forEach((key, p) -> {
            Person old = before.get(key);
            if (old == null) {
                changes.add(change(RepresentativeChange.Kind.ADDED, p, null));
            } else if (!old.fullName().equals(p.fullName())) {
                changes.add(change(RepresentativeChange.Kind.RENAMED, p, old.fullName()));
            }
            // Чужденец: ключът е името, затова смяна само на датата не се вижда иначе.
            if (old != null && Manager.OTHER.equalsIgnoreCase(p.identifierType())
                    && !Objects.equals(old.identifier(), p.identifier())) {
                changes.add(change(RepresentativeChange.Kind.BIRTH_DATE_CHANGED, p, null));
                notes.add("Променена дата на раждане на " + p.fullName() + ": " + old.identifier() + " → " + p.identifier() + ".");
            }
        });
        before.forEach((key, p) -> {
            if (!after.containsKey(key)) {
                changes.add(change(RepresentativeChange.Kind.REMOVED, p, null));
            }
        });
        return changes;
    }

    private static Map<String, Person> byKey(List<Person> persons) {
        return persons.stream().collect(Collectors.toMap(
                p -> syncKey(p.identifierType(), p.identifier(), p.fullName()), p -> p, (a, b) -> a, LinkedHashMap::new));
    }

    private static RepresentativeChange change(RepresentativeChange.Kind kind, Person p, String previousFullName) {
        return new RepresentativeChange(kind, p.identifierType(), p.identifier(), p.fullName(), previousFullName);
    }

    /** Регистрите пишат „LNCh“ — в партидата пазим вида по TYPEID. */
    private static String canonicalType(String identifierType) {
        return Objects.requireNonNullElse(BgNationalIdentifiers.canonicalTypeId(identifierType), identifierType);
    }

    private static Person toPerson(Manager manager) {
        PersonName name = manager.name() != null ? manager.name() : PersonName.empty();
        String identifierType = manager.isForeign() ? Manager.OTHER
                : manager.identifierType() != null ? canonicalType(manager.identifierType()) : "EGN";
        return new Person(identifierType, Objects.requireNonNullElse(manager.identifier(), ""),
                Objects.requireNonNullElse(name.given(), ""), Optional.ofNullable(name.middle()),
                Objects.requireNonNullElse(name.family(), ""), Optional.of("REGIX"));
    }

    /** Ключ за съпоставяне на представител между ТР и партидата: за {@code OTHER} (чужденец без
     * ЕГН/ЛНЧ) — нормализираното име, без датата (тя може да липсва в ТР или да е попълнена ръчно);
     * иначе — идентификаторът. */
    public static String syncKey(String identifierType, String identifier, String fullName) {
        if (Manager.OTHER.equalsIgnoreCase(identifierType)) {
            String name = fullName == null ? "" : fullName.toLowerCase(Locale.ROOT)
                    .replaceAll("[\\s\\u00A0]+", " ").trim();
            return "OTHER|" + name;
        }
        return identifier;
    }

    private static String reason(RegistrySubjectStatus status) {
        return switch (status) {
            case DECEASED -> "Служебно заличаване поради смърт на физическото лице (чл. 8, ал. 2 ЗППИ, установено чрез ЕСГРАОН през М09).";
            case INCAPACITATED -> "Служебно заличаване поради поставяне на физическото лице под запрещение (чл. 8, ал. 2 ЗППИ, установено чрез ЕСГРАОН през М09).";
            case TERMINATED -> "Служебно заличаване поради прекратяване на юридическото лице (чл. 8, ал. 2 ЗППИ, установено чрез ТР/РЮЛНЦ през М09).";
            case DELETED -> "Служебно заличаване поради заличаване на юридическото лице от ТР/РЮЛНЦ (чл. 8, ал. 2 ЗППИ, установено през М09).";
            case ACTIVE, NOT_FOUND, UNAVAILABLE -> throw new IllegalArgumentException("Не е терминален статус: " + status);
        };
    }
}
