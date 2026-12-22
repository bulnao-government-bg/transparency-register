package bg.bulnao.trbg.m09.domain;

import java.util.List;

/**
 * Резултат от справка за юридическо лице — от Търговския регистър/РЮЛНЦ
 * ({@link RegistrySource#COMMERCIAL_REGISTER}) или от регистър БУЛСТАТ
 * ({@link RegistrySource#BULSTAT}) при празен отговор от ТР. Ползва се за
 * предварително попълване при вписване и за насрещна проверка на овластяване
 * (чл. 24 ЗЕУ) и на статуса на субекта (чл. 8, ал. 2 ЗППИ).
 *
 * <p>{@code managers} са лицата с ЕГН/ЛНЧ и чужденците без тях (вид {@code OTHER}, дата на раждане); {@code signing} носи начина на управление/представяне
 * и общия брой лица (виж {@link SigningInfo}); {@code liquidationOrInsolvency} е кодът от ТР
 * ({@code Liquidation}, {@code Insolvency}, …) или {@code null}.
 */
public record CommercialRegisterEntry(String registrationCode, String name, String legalFormAbbr,
                                       String legalFormName, String wayOfManagement, String wayOfRepresentation,
                                       RegistrySubjectStatus status, RegistrySource source, List<Manager> managers,
                                       String liquidationOrInsolvency, SigningInfo signing) {

    public CommercialRegisterEntry {
        managers = managers == null ? List.of() : List.copyOf(managers);
        signing = signing == null ? SigningInfo.UNKNOWN : signing;
    }

    public CommercialRegisterEntry(String registrationCode, String name, String legalFormAbbr,
                                    String legalFormName, String wayOfManagement, String wayOfRepresentation,
                                    RegistrySubjectStatus status, RegistrySource source, List<Manager> managers) {
        this(registrationCode, name, legalFormAbbr, legalFormName, wayOfManagement, wayOfRepresentation,
                status, source, managers, null, SigningInfo.UNKNOWN);
    }

    /** ЕГН/ЛНЧ на вписаните представляващи — за насрещна проверка на овластяване. */
    public List<String> representativeNationalIds() {
        return managers.stream()
                .filter(Manager::isNationalId)
                .map(Manager::identifier)
                .toList();
    }

    public boolean isRepresentative(String nationalId) {
        // .contains(null) хвърля NPE върху immutable List (виж код ревюто 2026-09-05);
        // липсващо ЕГН на представител просто означава "не е представител".
        return nationalId != null && representativeNationalIds().contains(nationalId);
    }
}
