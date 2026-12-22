package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;

/**
 * Критерии за разширено публично търсене (чл. 18, ал. 1 ЗППИ). Всички зададени
 * критерии се прилагат едновременно (И). {@code null}/празен критерий не филтрира.
 *
 * @param text              свободен текст — частично съвпадение по име/наименование,
 *                          имена на представители и наименования на декларирани проекти на актове
 * @param entryType         вид на лицето (ФЛ/ЮЛ)
 * @param status            статус (само публичните — REGISTERED/DEREGISTERED)
 * @param policyAreaCode    код на сфера на дейност (POLICYAREAS)
 * @param areaOfInterestCode код на област на интерес (AREAOFINTEREST)
 * @param nationalId        ЕГН/ЛНЧ — точно съвпадение (стойността не се разкрива, чл. 20 ЗППИ)
 * @param registrationCode  ЕИК — точно съвпадение
 * @param registrationNumber регистрационен номер — точно съвпадение
 */
public record RegistrySearchCriteria(
        String text,
        EntryType entryType,
        RegistrationStatus status,
        String policyAreaCode,
        String areaOfInterestCode,
        String nationalId,
        String registrationCode,
        String registrationNumber) {

    public boolean isEmpty() {
        return blank(text) && entryType == null && status == null
                && blank(policyAreaCode) && blank(areaOfInterestCode)
                && blank(nationalId) && blank(registrationCode) && blank(registrationNumber);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
