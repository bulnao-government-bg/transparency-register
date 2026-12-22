package bg.bulnao.trbg.m09.adapter.out.regix;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Конфигурация на интеграцията с RegiX (виж docs/regix-integration.md,
 * docs/regix-setup.md). {@code mode=mock} (по подразбиране) → активни са
 * dev заглушките; {@code test}/{@code prod} → реалните SOAP адаптери.
 */
@ConfigurationProperties(prefix = "trbg.regix")
public record RegixProperties(
        Mode mode,
        String endpoint,
        String keystorePath,
        String keystorePassword,
        String administrationOid,
        String administrationName,
        String employeeIdentifier,
        String employeeNames,
        String employeePosition,
        String responsiblePerson,
        String lawReason,
        String lawReasonReconcile,
        long reconcileDelayMs,
        boolean logRawXml) {

    public enum Mode { MOCK, TEST, PROD }

    public RegixProperties {
        if (mode == null) {
            mode = Mode.MOCK;
        }
        if (administrationName == null || administrationName.isBlank()) {
            administrationName = "Сметна палата на Република България";
        }
        if (reconcileDelayMs < 0) {
            reconcileDelayMs = 100;
        }
    }

    public boolean isReal() {
        return mode != Mode.MOCK;
    }
}
