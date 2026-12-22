package bg.bulnao.trbg.m08.domain;

/**
 * Ниво на осигуреност на средството за електронна идентификация
 * (чл. 5, ал. 2, т. 1–3 ЗЕУ; eIDAS). Достъпът до журналните данни за субекта
 * изисква HIGH (чл. 12, ал. 7 НОИИСРЕАУ).
 */
public enum AssuranceLevel {
    LOW,
    SUBSTANTIAL,
    HIGH
}
