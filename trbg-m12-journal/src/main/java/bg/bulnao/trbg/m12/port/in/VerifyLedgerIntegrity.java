package bg.bulnao.trbg.m12.port.in;

import bg.bulnao.trbg.m12.domain.LedgerIntegrityReport;

/**
 * Проверка на целостта на ЦЕЛИЯ журнал (всички вериги по агрегати), не само на един
 * агрегат (виж {@link ReadJournal#verifyIntegrity}) — за административния екран
 * "Одитен журнал" (ADMINISTRATOR-only), при периодична проверка дали е нарушена
 * целостта на журнала на действията.
 */
public interface VerifyLedgerIntegrity {

    LedgerIntegrityReport verify();
}
