package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CommercialRegisterEntry;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySource;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.domain.RegixUnavailableException;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import bg.bulnao.trbg.m09.domain.SigningInfo;
import bg.bulnao.trbg.m09.port.out.CommercialRegisterPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Реален RegiX адаптер за ЮЛ: опитва Търговския регистър
 * ({@code AVTRAdapter…ITRAPI.GetActualStateV3}) и при празен отговор — регистър
 * БУЛСТАТ ({@code AVBulstat2Adapter…IAVBulstat2API.GetStateOfPlay}).
 *
 * <p>БУЛСТАТ връща статуса като номенклатурен код ({@code State/State/Code}): само {@code 571} е
 * действащ, останалите са терминални (виж {@code statusFromBulstat}) и водят до служебно заличаване от
 * М03 както ТР. Виж docs/regix-integration.md.
 */
@Component
@ConditionalOnExpression("!'${trbg.regix.mode:mock}'.equalsIgnoreCase('mock')")
class RegixCommercialRegisterAdapter implements CommercialRegisterPort {

    private static final Logger log = LoggerFactory.getLogger(RegixCommercialRegisterAdapter.class);

    static final String TR_OPERATION = "TechnoLogica.RegiX.AVTRAdapter.APIService.ITRAPI.GetActualStateV3";
    static final String BULSTAT_OPERATION = "TechnoLogica.RegiX.AVBulstat2Adapter.APIService.IAVBulstat2API.GetStateOfPlay";
    private static final String TR_NS = "http://egov.bg/RegiX/AV/TR/ActualStateRequestV3";
    private static final String BULSTAT_NS = "http://www.bulstat.bg/GetStateOfPlayRequest";
    /** Само нужните обстоятелства (по-малък отговор, по-малко лични данни): 00070/00071 управители, 00080
     * начин на управление, 00100/00101/00102/00103 представители (00103 — ФЛНЦ/фондации), 00110 начин на представляване, 00270/00273
     * заличаване на търговеца/закриване на партида. Наименованието, ЕИК и правната форма идват от
     * {@code Deed} (връща се винаги, независимо от FieldList) — 00010/00020/00030 не са нужни. */
    private static final String TR_FIELD_LIST = "0007,00080,0010,00110,00270,00273";
    private static final Set<String> DELETION_FIELDS = Set.of("00270", "00273");
    private static final Set<String> MANAGEMENT_FIELDS = Set.of("00070", "00071");
    private static final Set<String> REPRESENTATION_FIELDS = Set.of("00100", "00101", "00102", "00103");

    private final RegixClient client;
    private final RegixProperties props;
    // ponytail: временен диагностичен байпас (виж docs/regix-integration.md) — проверява дали
    // тестовата среда на ТР GetActualState е data-driven по UIC. Маха се след потвърждение от ИА ИЕУ.
    private final boolean skipTr;
    /** true → заявката е БЕЗ {@code FieldList} и ТР връща всички вписани обстоятелства (за диагностика със
     * {@code trbg.regix.log-raw-xml}); false → само {@link #TR_FIELD_LIST}. Какво се чете не се променя. */
    private final boolean fetchAllFields;

    RegixCommercialRegisterAdapter(RegixClient client, RegixProperties props,
                                    @Value("${trbg.regix.skip-tr:false}") boolean skipTr,
                                    @Value("${trbg.regix.tr-fetch-all-fields:false}") boolean fetchAllFields) {
        this.client = client;
        this.props = props;
        this.skipTr = skipTr;
        this.fetchAllFields = fetchAllFields;
        if (fetchAllFields) {
            log.warn("trbg.regix.tr-fetch-all-fields=true — ТР се пита БЕЗ FieldList (всички обстоятелства, "
                    + "вкл. съдружници, залози и др. лични данни). Само за диагностика, не оставяй включено трайно.");
        }
        if (skipTr) {
            log.warn("trbg.regix.skip-tr=true — ТР (GetActualState) се пропуска, вика се само БУЛСТАТ. "
                    + "Само за диагностика, не оставяй включено трайно.");
        }
    }

    @Override
    public Optional<CommercialRegisterEntry> lookup(String registrationCode, LookupContext context) {
        if (registrationCode == null || registrationCode.isBlank()) {
            return Optional.empty();
        }
        RegixCallContext rc = RegixCallContext.from(context, props);
        String code = RegixXml.escape(registrationCode);
        String masked = RegixXml.maskTail(registrationCode);

        RegixUnavailableException trFailure = null;
        if (!skipTr) {
            try {
                Optional<CommercialRegisterEntry> tr = client
                        .execute(TR_OPERATION, "<ActualStateRequestV3 xmlns=\"" + TR_NS + "\"><UIC>" + code
                                + "</UIC>" + (fetchAllFields ? "" : "<FieldList>" + TR_FIELD_LIST + "</FieldList>")
                                + "</ActualStateRequestV3>", rc, masked)
                        .flatMap(r -> mapTradeRegister(registrationCode, r));
                if (tr.isPresent()) {
                    return tr;
                }
            } catch (RegixUnavailableException e) {
                trFailure = e; // недостъпен по ТР — все пак опитай БУЛСТАТ, преди да се откажем
            }
        }
        Optional<Element> response;
        try {
            response = client.execute(BULSTAT_OPERATION,
                    "<GetStateOfPlayRequest xmlns=\"" + BULSTAT_NS + "\"><UIC>" + code + "</UIC></GetStateOfPlayRequest>", rc, masked);
        } catch (RegixUnavailableException bulstatFailure) {
            // и двата регистъра недостъпни -> хвърли (ТР грешката е по-информативна, ако я имаме)
            throw trFailure != null ? trFailure : bulstatFailure;
        }
        Optional<CommercialRegisterEntry> bulstat = response.flatMap(r -> mapBulstat(registrationCode, r));
        // При паднал ТР "няма го в БУЛСТАТ" и "пререгистриран в ТР" не са отговор за субекта: първото би
        // минало като NOT_FOUND без блокиране, второто — като DELETED и служебно заличаване.
        if (trFailure != null && (bulstat.isEmpty()
                || response.map(RegixCommercialRegisterAdapter::bulstatStateCode).filter("1"::equals).isPresent())) {
            throw trFailure;
        }
        return bulstat;
    }

    /**
     * {@code ActualStateResponseV3} → домейн запис. Празен отговор (няма партида в
     * ТР) → {@link Optional#empty()}, за да се опита БУЛСТАТ. „Празен" = липсват
     * И {@code DeedStatus}, И {@code UIC}, И {@code CompanyName} — само липсващо
     * {@code CompanyName} НЕ значи празно (затворените партиди може да нямат фирма, но
     * пак носят {@code DeedStatus}).
     *
     * <p>Обстоятелствата са плосък списък {@code Record}, вложен в {@code Subdeeds/Subdeed}; само
     * подпартидата {@code SubUICType=1} (основни данни) носи управителите/представителите — клоновете
     * (3), прокурата (2) и т.н. се прескачат. Лице се взема от всеки {@code Subject} в запис с
     * подходящ {@code MainFieldIdent}, без значение от името на обвивката ({@code Representative},
     * {@code BoardManager2}, …) — виж docs/regix-integration.md.
     */
    static Optional<CommercialRegisterEntry> mapTradeRegister(String code, Element response) {
        Element deed = RegixXml.child(response, "Deed").orElse(null);
        if (deed == null) {
            return Optional.empty();
        }
        String company = RegixXml.text(deed, "CompanyName");
        String status = RegixXml.text(deed, "DeedStatus");
        String uic = RegixXml.text(deed, "UIC");
        if (company == null && status == null && uic == null) {
            return Optional.empty();
        }
        People management = new People();
        People representation = new People();
        Way managementWay = Way.NONE;
        Way representationWay = Way.NONE;
        boolean deletionRecorded = false;
        for (Element subdeed : RegixXml.descendants(deed, "Subdeed")) {
            if (!"1".equals(RegixXml.attr(subdeed, "SubUICType"))) {
                continue;
            }
            for (Element record : RegixXml.descendants(subdeed, "Record")) {
                Element mainField = RegixXml.child(record, "MainField").orElse(null);
                String field = mainField == null ? null : RegixXml.text(mainField, "MainFieldIdent");
                String role = mainField == null ? null : RegixXml.text(mainField, "MainFieldName");
                Element data = RegixXml.child(record, "RecordData").orElse(null);
                if (field == null || data == null) {
                    continue;
                }
                if (MANAGEMENT_FIELDS.contains(field)) {
                    management.add(data, role);
                } else if (REPRESENTATION_FIELDS.contains(field)) {
                    representation.add(data, role);
                } else if (DELETION_FIELDS.contains(field)) {
                    deletionRecorded = true;
                } else if ("00080".equals(field) && managementWay == Way.NONE) {
                    managementWay = Way.read(data);
                } else if ("00110".equals(field) && representationWay == Way.NONE) {
                    representationWay = Way.read(data);
                }
            }
        }
        Map<String, Manager> managers = new LinkedHashMap<>(management.identified);
        representation.identified.forEach(managers::putIfAbsent);
        // При ООД/ЕООД управителите (00070) са представляващите, а начинът им е вписан в 00110 —
        // 00080 и 00100 липсват (реален отговор, „Смарт Флоу Консултинг" ООД, 2026-11-27). Без това
        // начинът на управителите оставаше „неизвестен" и всяко такова дружество отиваше в проверка.
        RepresentationMode managementMode = managementWay == Way.NONE && representation.everyone.isEmpty()
                ? representationWay.mode : managementWay.mode;
        SigningInfo signing = new SigningInfo(managementMode, management.everyone.size(),
                management.identifiedIds(), representationWay.mode, representation.everyone.size(),
                representation.identifiedIds());
        return Optional.of(new CommercialRegisterEntry(code, company == null ? "" : company,
                RegixXml.text(deed, "LegalForm"), null, managementWay.text, representationWay.text,
                statusFromDeed(status, deletionRecorded), RegistrySource.COMMERCIAL_REGISTER, List.copyOf(managers.values()),
                RegixXml.text(deed, "LiquidationOrInsolvency"), signing));
    }

    /** Лицата на един списък обстоятелства: с ЕГН/ЛНЧ (връщат се) и всички (за броя при "заедно"). */
    private static final class People {
        final Map<String, Manager> identified = new LinkedHashMap<>();
        final Set<String> everyone = new LinkedHashSet<>();

        void add(Element recordData, String role) {
            // 00100/00132/00140 носят лицето в <Subject>, 00070 (управител) — в <Person> (реален отговор,
            // 2026-11-01); празният <Person> до непразен <Subject> във Representative се прескача по-долу.
            List<Element> subjects = new ArrayList<>(RegixXml.descendants(recordData, "Subject"));
            subjects.addAll(RegixXml.descendants(recordData, "Person"));
            for (Element subject : subjects) {
                String indent = RegixXml.text(subject, "Indent");
                String name = RegixXml.text(subject, "Name");
                String type = RegixXml.text(subject, "IndentType");
                if (indent == null && name == null) {
                    continue; // празен Subject/Person
                }
                String key = (type == null ? "" : type.toLowerCase(Locale.ROOT)) + "|"
                        + (indent != null ? indent : name);
                everyone.add(key);
                // ЕГН/ЛНЧ; чужденец без тях е с IndentType=BirthDate (Indent е дата на раждане) — връща се
                // като OTHER, но не влиза в signing ids/насрещна проверка по ЕГН.
                if (indent != null && type != null && (type.equalsIgnoreCase("EGN") || type.toUpperCase(Locale.ROOT).startsWith("LN"))) {
                    identified.putIfAbsent(key, new Manager(indent, type, PersonName.ofFullName(name), role));
                } else if ("BirthDate".equalsIgnoreCase(type) && name != null && !name.isBlank()) {
                    // без име чужденецът не е самоличен — не се връща (празен представляващ)
                    String date = BirthDates.toIsoOrEmpty(indent);
                    identified.putIfAbsent("other|" + date + "|" + name,
                            new Manager(date, Manager.OTHER, PersonName.ofFullName(name), role));
                }
            }
        }

        List<String> identifiedIds() {
            return identified.values().stream().filter(Manager::isNationalId).map(Manager::identifier).toList();
        }
    }

    /** Начин на управление/представляване от {@code 00080}/{@code 00110}: режим + текст за API-то. */
    private record Way(RepresentationMode mode, String text) {
        static final Way NONE = new Way(RepresentationMode.UNKNOWN, null);

        /**
         * Атрибути {@code jointly/severally/otherWay="1"} (ТР примерни данни за 00110); ако ги няма —
         * свободен текст ("заедно"/"поотделно"). {@code severally} стига, независимо от {@code jointly}.
         */
        static Way read(Element recordData) {
            Element el = RegixXml.firstChildElement(recordData).orElse(recordData);
            String j = RegixXml.attr(el, "jointly");
            String s = RegixXml.attr(el, "severally");
            String o = RegixXml.attr(el, "otherWay");
            if (j != null || s != null || o != null) {
                boolean jointly = flag(j);
                boolean severally = flag(s);
                boolean other = flag(o);
                List<String> parts = new ArrayList<>();
                if (jointly) {
                    parts.add("Заедно");
                }
                if (severally) {
                    parts.add("Поотделно");
                }
                if (other) {
                    parts.add("Друг начин");
                }
                RepresentationMode mode = severally ? RepresentationMode.SEVERALLY
                        : jointly ? RepresentationMode.JOINTLY
                        : other ? RepresentationMode.OTHER : RepresentationMode.UNKNOWN;
                return new Way(mode, parts.isEmpty() ? null : String.join(" и ", parts));
            }
            String text = RegixXml.text(el);
            if (text == null) {
                return NONE;
            }
            String low = text.toLowerCase(Locale.ROOT);
            RepresentationMode mode = low.contains("поотделно") ? RepresentationMode.SEVERALLY
                    : low.contains("заедно") ? RepresentationMode.JOINTLY : RepresentationMode.OTHER;
            return new Way(mode, text);
        }

        private static boolean flag(String v) {
            return "1".equals(v) || "true".equalsIgnoreCase(v);
        }
    }

    /**
     * {@code StateOfPlay} → домейн запис. Статусът е от {@code State/State/Code} (само {@code 571} е
     * действащ), начинът на представляване — от {@code RepresentationType} (организацията като цяло,
     * номенклатура 2002), лицата — от {@code Managers} (без {@code CollectiveBodies} и {@code Partners}).
     */
    static Optional<CommercialRegisterEntry> mapBulstat(String code, Element response) {
        String name = RegixXml.descendant(response, "CyrillicFullName").map(RegixXml::text).orElse(null);
        if (name == null) {
            return Optional.empty();
        }
        List<Manager> managers = new ArrayList<>();
        Set<String> everyone = new LinkedHashSet<>();
        for (Element managersBlock : RegixXml.descendants(response, "Managers")) {
            // пропускаме заличените вписвания (OperationType=erase)
            if ("erase".equalsIgnoreCase(RegixXml.text(managersBlock, "OperationType"))) {
                continue;
            }
            for (Element np : RegixXml.descendants(managersBlock, "NaturalPersonSubject")) {
                String egn = RegixXml.text(np, "EGN");
                String fullName = RegixXml.text(np, "CyrillicName");
                if (egn == null && (fullName == null || fullName.isBlank())) {
                    continue; // без ЕГН и без име — безименен представляващ не се връща
                }
                if (egn == null) { // чужденец без ЕГН — OTHER с дата на раждане
                    managers.add(new Manager(BirthDates.toIsoOrEmpty(RegixXml.text(np, "BirthDate")), Manager.OTHER,
                            PersonName.ofFullName(fullName), "Управители"));
                } else {
                    managers.add(new Manager(egn, "EGN", PersonName.ofFullName(fullName), "Управители"));
                }
                everyone.add(egn != null ? "EGN|" + egn : "name|" + fullName);
            }
        }
        List<Manager> distinct = dedupe(managers);

        Element rep = latest(RegixXml.children(response, "RepresentationType"));
        String repCode = rep == null ? null : RegixXml.child(rep, "Type").map(t -> RegixXml.text(t, "Code")).orElse(null);
        RepresentationMode repMode = "1".equals(repCode) ? RepresentationMode.JOINTLY
                : "2".equals(repCode) ? RepresentationMode.SEVERALLY
                : "3".equals(repCode) ? RepresentationMode.OTHER : RepresentationMode.UNKNOWN;
        String repNote = rep == null ? null : RegixXml.child(rep, "Description").map(d -> {
            String t = RegixXml.text(d);
            return t == null || t.length() <= 300 ? t : t.substring(0, 300);
        }).orElse(null);
        String repWay = switch (repMode) {
            case JOINTLY -> "Заедно";
            case SEVERALLY -> "Поотделно";
            case OTHER -> "По друг начин";
            default -> null;
        };
        SigningInfo signing = new SigningInfo(RepresentationMode.UNKNOWN, 0, List.of(), repMode, everyone.size(),
                distinct.stream().filter(Manager::isNationalId).map(Manager::identifier).toList(), repNote);

        String stateCode = bulstatStateCode(response);
        String legalFormCode = RegixXml.child(response, "Subject")
                .flatMap(s -> RegixXml.child(s, "LegalEntitySubject"))
                .flatMap(l -> RegixXml.child(l, "LegalForm"))
                .map(f -> RegixXml.text(f, "Code")).orElse(null);
        return Optional.of(new CommercialRegisterEntry(code, name, BulstatLegalForms.abbr(legalFormCode),
                BulstatLegalForms.name(legalFormCode), null, repWay, statusFromBulstat(stateCode),
                RegistrySource.BULSTAT, distinct, liquidationFromBulstat(stateCode), signing));
    }

    private static String bulstatStateCode(Element response) {
        Element state = latest(RegixXml.children(response, "State"));
        return state == null ? null : RegixXml.child(state, "State").map(s -> RegixXml.text(s, "Code")).orElse(null);
    }

    /** Най-новият по {@code EntryTime} от повтарящите се обстоятелства (ISO дата → лексикографски ред). */
    private static Element latest(List<Element> blocks) {
        Element best = null;
        String bestTime = null;
        for (Element b : blocks) {
            String t = RegixXml.text(b, "EntryTime");
            if (best == null || (t != null && (bestTime == null || t.compareTo(bestTime) > 0))) {
                best = b;
                bestTime = t;
            }
        }
        return best;
    }

    /**
     * Номенклатура "Състояние": само {@code 571} (развиващ дейност) е действащ; {@code 1} (пререгистриран в
     * ТР) и {@code 2} (архивиран) → {@code DELETED}; {@code 572}/{@code 573}/{@code 574}/{@code 575} →
     * {@code TERMINATED}. Липсващ или непознат код → {@code ACTIVE} (не заличаваме по неразпознат код).
     */
    private static RegistrySubjectStatus statusFromBulstat(String stateCode) {
        if (stateCode == null) {
            return RegistrySubjectStatus.ACTIVE;
        }
        return switch (stateCode) {
            case "1", "2" -> RegistrySubjectStatus.DELETED;
            case "572", "573", "574", "575" -> RegistrySubjectStatus.TERMINATED;
            default -> RegistrySubjectStatus.ACTIVE;
        };
    }

    /** Същите стойности като ТР {@code LiquidationOrInsolvency}, за да ги показва UI-ят еднакво. */
    private static String liquidationFromBulstat(String stateCode) {
        if (stateCode == null) {
            return null;
        }
        return switch (stateCode) {
            case "574" -> "Liquidation";
            case "572", "573" -> "Insolvency";
            default -> null;
        };
    }

    /**
     * Еднократно на (тип, идентификатор) — ТР повтаря един представляващ в
     * няколко раздела. Редовете без идентификатор се пазят всичките (не може да
     * се дедупват сигурно).
     */
    private static List<Manager> dedupe(List<Manager> managers) {
        Map<String, Manager> byKey = new LinkedHashMap<>();
        List<Manager> keyless = new ArrayList<>();
        for (Manager m : managers) {
            String id = m.identifier() == null ? "" : m.identifier().trim();
            if (id.isEmpty() && !m.isForeign()) {
                keyless.add(m);
                continue;
            }
            String key = (m.identifierType() == null ? "" : m.identifierType().toLowerCase(Locale.ROOT)) + "|" + id
                    + (m.isForeign() ? "|" + (m.name() == null ? "" : m.name().fullName()) : "");
            byKey.putIfAbsent(key, m);
        }
        List<Manager> out = new ArrayList<>(byKey.values());
        out.addAll(keyless);
        return List.copyOf(out);
    }

    /**
     * {@code DeedStatus}: {@code N}/{@code E} — действаща партида, {@code C}/{@code L} — затворена
     * (нова/пререгистрирана по БУЛСТАТ) → {@code DELETED}. Потвърдено от Сметната палата; при
     * проблем в реална експлоатация се коригира. Вписване за заличаване ({@code 00270}/{@code 00273})
     * също значи {@code DELETED}, дори {@code DeedStatus} още да е отворен.
     */
    private static RegistrySubjectStatus statusFromDeed(String deedStatus, boolean deletionRecorded) {
        return deletionRecorded || "C".equalsIgnoreCase(deedStatus) || "L".equalsIgnoreCase(deedStatus)
                ? RegistrySubjectStatus.DELETED : RegistrySubjectStatus.ACTIVE;
    }
}
