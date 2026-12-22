package bg.bulnao.trbg.m01.port.out;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.IdentityKey;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m01.domain.RegistryRecord;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Изходен порт за текущото състояние на партидата. За разлика от журнала (М12, което
 * е историята), тук се пази материализираното "сегашно" състояние — нужно на
 * агрегата, за да се зареди и да приложи следваща команда. Реализацията пази
 * състоянието в отделна таблица, различна от journal_entry (М12 остава единственият
 * append-only исторически източник, тази таблица е само работна проекция).
 */
public interface RegistryRecordRepository {

    void save(RegistryRecord record);

    Optional<RegistryRecord> findById(RegistryIdentifier id);

    Optional<RegistryRecord> findByRegistrationNumber(String registrationNumber);

    List<RegistryRecord> findByDeclarant(IdentityKey declarant);

    List<RegistryRecord> findByStatus(RegistrationStatus status);

    /** Партиди, достъпни за акаунта — или accountId собственост, или самоличностно
     * съвпадение (Самоличност за ФЛ / представител за ЮЛ) — виж docs/superpowers/specs/
     * 2026-08-20-identity-based-registry-access-design.md. */
    List<RegistryRecord> findAccessibleBy(UUID accountId, String personIdentifier);

    /** @return броят заличени записи. */
    int deleteByStatus(RegistrationStatus status);

    /** Изтрива една партида по идентификатор (недовършена чернова, зарязана от подателя —
     * никога не е била публична, затова просто се маха от проекцията, без журнален запис). */
    void deleteById(RegistryIdentifier id);

    /** Има ли вече АКТИВНА партида (виж {@link RegistrationStatus#ACTIVE_FOR_UNIQUENESS}) за
     * същото лице/дружество — при безвъзмездно представителство ({@code principal} празно) за
     * самата самоличност изобщо, при възмездно — за същата двойка (самоличност, възложител).
     * Виж {@code RegistryRecordService#submit}. */
    boolean existsActiveDuplicate(IdentityKey declarant, Optional<IdentityKey> principal);
}
