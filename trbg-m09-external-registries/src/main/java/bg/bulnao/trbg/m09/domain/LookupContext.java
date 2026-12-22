package bg.bulnao.trbg.m09.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Контекст на една справка към първичен регистър — определя правното основание
 * и служебната информация, подавана към RegiX (виж docs/regix-integration.md
 * § CallContext).
 *
 * @param registryRecordId   партидата за журнала (корелация); {@code null} при autofill преди да има партида
 * @param serviceReference   стойност за RegiX {@code ServiceURI} (рег. номер / „eik:…")
 * @param purpose            вписване/промяна (М01/М02) или равнение (М03)
 * @param operatorReference  id на текущия потребител ({@code user_account.id}); {@code null} за автоматичните цикли
 */
public record LookupContext(RegistryIdentifier registryRecordId, String serviceReference,
                             Purpose purpose, String operatorReference) {

    public enum Purpose { REGISTRATION, RECONCILIATION }

    public static LookupContext reconciliation(RegistryIdentifier registryRecordId) {
        return new LookupContext(registryRecordId,
                registryRecordId == null ? "без-преписка" : registryRecordId.asUuid().toString(),
                Purpose.RECONCILIATION, null);
    }

    public static LookupContext registration(RegistryIdentifier registryRecordId, String serviceReference,
                                              String operatorReference) {
        return new LookupContext(registryRecordId, serviceReference, Purpose.REGISTRATION, operatorReference);
    }
}
