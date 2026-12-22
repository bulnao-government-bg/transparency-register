package bg.bulnao.trbg.m01.adapter.out.persistence;

import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.out.RegistryRecordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class RegistryRecordRepositoryAdapter implements RegistryRecordRepository {

    private final RegistryRecordJpaRepository jpaRepository;

    RegistryRecordRepositoryAdapter(RegistryRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(RegistryRecord record) {
        String particularsJson = PayloadJson.serialize(record.particulars());
        String principalType = record.principal()
                .map(p -> p instanceof NaturalPersonPrincipal ? "NP" : "LP")
                .orElse(null);
        String principalJson = record.principal().map(PayloadJson::serialize).orElse(null);
        String policyAreasJson = PayloadJson.serialize(new StringList(record.policyAreas()));
        String areaOfInterestJson = PayloadJson.serialize(new StringList(record.areaOfInterest()));
        String draftActsJson = PayloadJson.serialize(new DraftActReferenceList(record.draftActs()));
        IdentityKey declarantKey = IdentityKey.of(record.particulars());
        Optional<IdentityKey> principalKey = record.principal().map(IdentityKey::of);

        try {
            // flush веднага — иначе INSERT-ът се отлага до commit и catch-ът не го вижда
            jpaRepository.saveAndFlush(new RegistryRecordEntity(
                    record.id().asUuid(),
                    record.entryType().name(),
                    record.status().name(),
                    record.registrationNumber().map(RegistrationNumber::value).orElse(null),
                    record.deregistrationType().map(Enum::name).orElse(null),
                    particularsJson,
                    principalType,
                    principalJson,
                    policyAreasJson,
                    areaOfInterestJson,
                    draftActsJson,
                    record.accountId().orElse(null),
                    record.sealedDeclarationHash().orElse(null),
                    record.sealedDeclarationDocument().orElse(null),
                    declarantKey.identifierType(),
                    declarantKey.identifier(),
                    principalKey.map(IdentityKey::identifierType).orElse(null),
                    principalKey.map(IdentityKey::identifier).orElse(null),
                    Instant.now()).withLifecycle(record.registeredAt().orElse(null),
                    record.deregisteredAt().orElse(null), record.deregistrationReason().orElse(null)));
        } catch (DataIntegrityViolationException e) {
            // Само за конкурентно подаване, паднало между app-level проверката
            // (RegistryRecordService#requireNoActiveDuplicate) и това save() — самата
            // проверка вече е хванала честия случай; тук е само последната линия на защита
            // (partial unique индексите от V25__m01_active_partida_uniqueness_indexes.sql).
            if (!String.valueOf(e.getMostSpecificCause().getMessage()).contains("uq_registry_record_active_")) {
                throw e;
            }
            throw duplicateActivePartidaException(record);
        }
    }

    private static DomainException duplicateActivePartidaException(RegistryRecord record) {
        String subject = record.entryType() == EntryType.NATURAL_PERSON ? "лице" : "дружество";
        String message = record.principal().isPresent()
                ? "Вече има активна възмездна партида за това " + subject + " към същия възложител."
                : "Вече има активна безвъзмездна партида за това " + subject + ".";
        return new DomainException(message);
    }

    @Override
    public boolean existsActiveDuplicate(IdentityKey declarant, Optional<IdentityKey> principal) {
        List<String> activeStatuses = RegistrationStatus.ACTIVE_FOR_UNIQUENESS.stream().map(Enum::name).toList();
        return principal
                .map(p -> jpaRepository
                        .existsByDeclarantIdentifierTypeAndDeclarantIdentifierAndPrincipalIdentifierTypeAndPrincipalIdentifierAndStatusIn(
                                declarant.identifierType(), declarant.identifier(),
                                p.identifierType(), p.identifier(), activeStatuses))
                .orElseGet(() -> jpaRepository.existsByDeclarantIdentifierTypeAndDeclarantIdentifierAndPrincipalJsonIsNullAndStatusIn(
                        declarant.identifierType(), declarant.identifier(), activeStatuses));
    }

    @Override
    public Optional<RegistryRecord> findById(RegistryIdentifier id) {
        return jpaRepository.findById(id.asUuid()).map(this::toDomain);
    }

    @Override
    public Optional<RegistryRecord> findByRegistrationNumber(String registrationNumber) {
        return jpaRepository.findFirstByRegistrationNumber(registrationNumber).map(this::toDomain);
    }

    @Override
    public List<RegistryRecord> findByDeclarant(IdentityKey declarant) {
        return jpaRepository.findByDeclarantIdentifierTypeAndDeclarantIdentifier(
                declarant.identifierType(), declarant.identifier()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<RegistryRecord> findByStatus(RegistrationStatus status) {
        return jpaRepository.findByStatus(status.name()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<RegistryRecord> findAccessibleBy(UUID accountId, String personIdentifier) {
        String type = BgNationalIdentifiers.typeIdCodeOf(personIdentifier);
        return jpaRepository.findAccessibleBy(accountId, type, personIdentifier).stream().map(this::toDomain).toList();
    }

    @Override
    public int deleteByStatus(RegistrationStatus status) {
        return (int) jpaRepository.deleteByStatus(status.name());
    }

    @Override
    public void deleteById(RegistryIdentifier id) {
        jpaRepository.deleteById(id.asUuid());
    }

    private RegistryRecord toDomain(RegistryRecordEntity e) {
        EntryType entryType = EntryType.valueOf(e.getEntryType());
        Particulars particulars = entryType == EntryType.NATURAL_PERSON
                ? PayloadJson.deserialize(e.getParticularsJson(), NaturalPersonParticulars.class)
                : PayloadJson.deserialize(e.getParticularsJson(), LegalEntityParticulars.class);
        // Principal е sealed (NP/LP) — Jackson не носи полиморфна типова информация тук
        // (както и Particulars по-горе), затова дискриминаторът е отделна колона (principal_type),
        // огледално на entry_type за particulars_json.
        Principal principal = e.getPrincipalJson() == null
                ? null
                : "NP".equals(e.getPrincipalType())
                        ? PayloadJson.deserialize(e.getPrincipalJson(), NaturalPersonPrincipal.class)
                        : PayloadJson.deserialize(e.getPrincipalJson(), LegalEntityPrincipal.class);
        List<String> policyAreas = PayloadJson.deserialize(e.getPolicyAreasJson(), StringList.class).items();
        List<String> areaOfInterest = PayloadJson.deserialize(e.getAreaOfInterestJson(), StringList.class).items();
        List<DraftActReference> draftActs =
                PayloadJson.deserialize(e.getDraftActsJson(), DraftActReferenceList.class).items();
        RegistrationNumber registrationNumber = e.getRegistrationNumber() == null
                ? null
                : RegistrationNumber.of(e.getRegistrationNumber());
        DeregistrationType deregistrationType = e.getDeregistrationType() == null
                ? null
                : DeregistrationType.valueOf(e.getDeregistrationType());

        return RegistryRecord.restore(
                RegistryIdentifier.of(e.getId()), entryType, particulars, principal,
                policyAreas, areaOfInterest, draftActs,
                RegistrationStatus.valueOf(e.getStatus()), registrationNumber, deregistrationType,
                e.getAccountId(), e.getSealedDeclarationHash(), e.getSealedDeclarationDocument(),
                e.getLastModifiedAt())
                .withLifecycle(e.getRegisteredAt(), e.getDeregisteredAt(), e.getDeregistrationReason());
    }

    /** Обвивка за (де)сериализация на списък — {@code PayloadJson} работи с {@code Class<T>}, не с generic колекции. */
    private record StringList(List<String> items) {
    }

    private record DraftActReferenceList(List<DraftActReference> items) {
    }
}
