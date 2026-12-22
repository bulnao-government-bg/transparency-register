package bg.bulnao.trbg.m01.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface RegistryRecordJpaRepository extends JpaRepository<RegistryRecordEntity, UUID> {

    List<RegistryRecordEntity> findByStatus(String status);

    Optional<RegistryRecordEntity> findFirstByRegistrationNumber(String registrationNumber);

    List<RegistryRecordEntity> findByDeclarantIdentifierTypeAndDeclarantIdentifier(String identifierType, String identifier);

    /** Виж {@code RegistryRecordRepositoryAdapter#findAccessibleBy} за извеждането на
     * {@code type} (TYPEID код) от суровия личен идентификатор. CAST(... AS text) избягва
     * "could not determine polymorphic type" при NULL bind параметър в jsonb_build_object —
     * същият клас Postgres/JDBC type-inference проблем, документиран в CLAUDE.md за М12.
     * Containment-ът е върху ЦЯЛАТА {@code particulars_json} колона (needle-ът увива
     * "person"/"representatives" обратно в оригиналната форма на документа), не върху
     * извлечен под-израз — само containment спрямо цялата индексирана колона се ускорява
     * от GIN индекса (V20); containment спрямо {@code particulars_json -> 'person'} НЕ би
     * го ползвал, дори колоната да е индексирана. */
    @Query(value = """
            SELECT re.* FROM registry_record re
            WHERE re.account_id = :accountId
               OR re.particulars_json @> jsonb_build_object('person',
                    jsonb_build_object('identifierType', CAST(:type AS text), 'identifier', CAST(:personIdentifier AS text)))
               OR re.particulars_json @> jsonb_build_object('representatives',
                    jsonb_build_array(jsonb_build_object('identifierType', CAST(:type AS text), 'identifier', CAST(:personIdentifier AS text))))
            """, nativeQuery = true)
    List<RegistryRecordEntity> findAccessibleBy(@Param("accountId") UUID accountId, @Param("type") String type,
                                                 @Param("personIdentifier") String personIdentifier);

    long deleteByStatus(String status);

    /** Безвъзмездна активна партида за същата самоличност — виж
     * {@code RegistryRecordRepositoryAdapter#existsActiveDuplicate}. */
    boolean existsByDeclarantIdentifierTypeAndDeclarantIdentifierAndPrincipalJsonIsNullAndStatusIn(
            String declarantIdentifierType, String declarantIdentifier, List<String> activeStatuses);

    /** Възмездна активна партида за същата двойка (самоличност, възложител) — {@code =} никога
     * не съвпада с {@code NULL}, затова автоматично изключва безвъзмездните редове (там
     * principal_identifier_type/principal_identifier са {@code NULL}), без нужда от изрично
     * "principal_json IS NOT NULL" условие. */
    boolean existsByDeclarantIdentifierTypeAndDeclarantIdentifierAndPrincipalIdentifierTypeAndPrincipalIdentifierAndStatusIn(
            String declarantIdentifierType, String declarantIdentifier, String principalIdentifierType,
            String principalIdentifier, List<String> activeStatuses);
}
