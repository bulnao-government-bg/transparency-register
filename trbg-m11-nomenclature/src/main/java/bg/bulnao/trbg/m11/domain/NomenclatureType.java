package bg.bulnao.trbg.m11.domain;

/**
 * Видове контролирани речници, поддържани от М11 (чл. 5, ал. 4 от Наредбата;
 * чл. 11, ал. 6 НОИИСРЕАУ). Списъкът се разширява при нужда, но самите
 * стойности вътре във всеки вид се версионират в базата, не в кода.
 */
public enum NomenclatureType {
    /** Вид идентификатор на физическо лице (ЕГН/ЛНЧ/друго) — поле {@code identifierType} при вписване (М01/М02). */
    TYPEID,
    /** Вид представител на интереси — физическо (NP) или юридическо лице (LP). Използва се и за CDR02/CDR03 (кой плаща). */
    LTYPE,
    /** Сфери на дейност (области на политики) — поле {@code policyAreas} при вписване, многозначно (1..*). */
    POLICYAREAS,
    /** Органи/лица по чл. 5 ЗППИ и общински администрации — поле {@code areaOfInterest} при вписване, многозначно (1..*). */
    AREAOFINTEREST,
    /** Правна форма на юридическо лице. */
    LEGAL_FORM,
    /** Държава / чуждестранен регистрационен орган (ISO 3166-1 alpha-2). */
    COUNTRY,
    /** Видове организации по чл. 5, ал. 3 от Наредбата. */
    ORGANIZATION_TYPE,
    /** Вид на проект на акт, посочен при вписване — сигнатура от НС / номер от ПОК / друго. */
    ACTTYPE,
    /** Възмездност на представителството (декларация "срещу заплащане"/"безплатно"). */
    DECLPAYFREE;

    /** {@code valueOf(...)} на URL path сегмент (регистронезависимо), без изключение —
     * връща {@link Optional#empty()} за непозната стойност; извикващият (контролерен слой)
     * решава какъв HTTP статус отговаря (домейнът не борави с HTTP). Споделено между
     * {@code NomenclatureController} и {@code NomenclatureAdminController} (бяха дублирали
     * идентична try/catch логика, виж код ревюто от 2026-09-05). */
    public static java.util.Optional<NomenclatureType> fromPathSegment(String raw) {
        try {
            return java.util.Optional.of(valueOf(raw.toUpperCase()));
        } catch (IllegalArgumentException e) {
            return java.util.Optional.empty();
        }
    }
}
