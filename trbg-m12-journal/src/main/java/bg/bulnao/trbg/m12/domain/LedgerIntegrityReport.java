package bg.bulnao.trbg.m12.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.Instant;
import java.util.List;

/**
 * Резултат от пълна проверка на целостта на журнала — за разлика от
 * {@code ReadJournal.verifyIntegrity(aggregateId)} (една верига), обхожда веригите на
 * ВСИЧКИ агрегати в журнала (виж {@code VerifyLedgerIntegrity}). {@code corruptedAggregateIds}
 * е празен ⇔ хешовете на всички проверени вериги съвпадат навсякъде.
 */
public record LedgerIntegrityReport(int aggregatesChecked, List<RegistryIdentifier> corruptedAggregateIds,
                                     Instant checkedAt) {

    public boolean intact() {
        return corruptedAggregateIds.isEmpty();
    }
}
