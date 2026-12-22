package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.m01.domain.IdentityKey;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;

import java.util.List;
import java.util.Optional;

/**
 * Опростена справка за скелета на М01. Реалният публичен портал (М06) ще чете от
 * отделна, оптимизирана за търсене проекция, не директно агрегата — виж бележката
 * в архитектурния документ, раздел 3.2 ("Публична зона: само четене от материализирани
 * проекции; ЕГН/ЛНЧ и данни за контакт са недостъпни на ниво модел на данните").
 */
public interface FindRegistryRecord {

    Optional<RegistryRecord> findById(RegistryIdentifier id);

    /** Ползва се от М03 за работния списък по чл. 7 от Наредбата. */
    List<RegistryRecord> findByStatus(RegistrationStatus status);

    /** По регистрационен номер (чл. 6, ал. 4) — напр. присъствал на среща в М04. */
    Optional<RegistryRecord> findByRegistrationNumber(String registrationNumber);

    /** Всички партиди на един декларатор (ЕГН/ЛНЧ или ЕИК), в произволен статус — за другите
     * активни партиди и предишните вписвания при заличаване/повторно вписване (docs/deregistration.md). */
    List<RegistryRecord> findByDeclarant(IdentityKey declarant);
}
