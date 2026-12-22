package bg.bulnao.trbg.m06.domain;

import java.time.Instant;

/**
 * Хронологичен запис за партида, извлечен от журнала на М12 — само видът на
 * събитието и момента, НИКОГА пълния payload (той може да съдържа ЕГН/ЛНЧ или
 * данни за контакт от предходни версии на обстоятелствата, чл. 20 ЗППИ).
 */
public record PublicRegistryHistoryEntry(String eventType, Instant occurredAt) {
}
