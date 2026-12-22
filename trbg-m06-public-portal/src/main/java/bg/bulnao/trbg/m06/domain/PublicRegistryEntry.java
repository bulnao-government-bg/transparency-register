package bg.bulnao.trbg.m06.domain;

import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;

import java.time.Instant;
import java.util.List;

/**
 * Публична проекция на партида (чл. 18, ал. 1 ЗППИ). НЕ съдържа ЕГН/ЛНЧ, дата
 * на раждане, е-поща или телефон (чл. 20 ЗППИ) — тези полета физически
 * отсъстват тук, вместо да разчитаме на филтриране при сериализация.
 * {@code registrationCode} (ЕИК) е публичен само за ЮЛ — за ФЛ винаги {@code null}.
 *
 * <p>{@code policyAreaCodes}/{@code areaOfInterestCodes} са многозначни от
 * версия V12 (М01) насам — spec на вписването (ekranRegistyr.xlsx) ги дефинира
 * с cardinality 1..*, не един код.
 *
 * <p>{@code principalName}/{@code principalRegistrationCode}/{@code principalCountry}
 * описват возложителя при възмездно представителство ({@code compensated == true}) —
 * само име, ЕИК/булстат (ЮЛ) и държава; ЕГН/ЛНЧ на возложителя не влиза в публичната
 * проекция по същата чл. 20 логика като за представителя на интереси.
 */
public record PublicRegistryEntry(String registrationNumber, EntryType entryType, RegistrationStatus status,
                                   String name, List<String> representatives,
                                   String registrationCode, List<String> policyAreaCodes,
                                   List<String> areaOfInterestCodes, boolean compensated,
                                   String principalName, String principalRegistrationCode, String principalCountry,
                                   List<PublicDraftAct> declaredDraftActs,
                                   Instant registeredAt, Instant deregisteredAt,
                                   List<String> previousRegistrationNumbers) {

    /** Без датите/предишните вписвания — за съществуващите call sites (тестове). */
    public PublicRegistryEntry(String registrationNumber, EntryType entryType, RegistrationStatus status,
                               String name, List<String> representatives, String registrationCode,
                               List<String> policyAreaCodes, List<String> areaOfInterestCodes, boolean compensated,
                               String principalName, String principalRegistrationCode, String principalCountry,
                               List<PublicDraftAct> declaredDraftActs) {
        this(registrationNumber, entryType, status, name, representatives, registrationCode, policyAreaCodes,
                areaOfInterestCodes, compensated, principalName, principalRegistrationCode, principalCountry,
                declaredDraftActs, null, null, List.of());
    }

    /** Без датите/предишните вписвания — удостоверяваните факти; снимките отпреди V56 нямат тези полета. */
    public PublicRegistryEntry withoutLifecycle() {
        return new PublicRegistryEntry(registrationNumber, entryType, status, name, representatives, registrationCode,
                policyAreaCodes, areaOfInterestCodes, compensated, principalName, principalRegistrationCode,
                principalCountry, declaredDraftActs);
    }
}
