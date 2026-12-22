package bg.bulnao.trbg.m01.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * Материализирано текущо състояние на партидата (работна проекция, НЕ историята —
 * историята е journal_entry в М12). {@code particularsJson}/{@code principalJson}
 * се сериализират през {@code PayloadJson} (kernel), не ръчно.
 */
@Entity
@Table(name = "registry_record")
public class RegistryRecordEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "entry_type", nullable = false, updatable = false, length = 32)
    private String entryType;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "registration_number", length = 32)
    private String registrationNumber;

    @Column(name = "deregistration_type", length = 32)
    private String deregistrationType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "particulars_json", nullable = false, columnDefinition = "jsonb")
    private String particularsJson;

    @Column(name = "principal_type", length = 8)
    private String principalType; // NP/LP — дискриминатор за principal_json (виж Principal, sealed)

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "principal_json", columnDefinition = "jsonb")
    private String principalJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "policy_areas_json", nullable = false, columnDefinition = "jsonb")
    private String policyAreasJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "area_of_interest_json", nullable = false, columnDefinition = "jsonb")
    private String areaOfInterestJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft_acts_json", nullable = false, columnDefinition = "jsonb")
    private String draftActsJson;

    @Column(name = "account_id")
    private UUID accountId; // nullable — виж V13__m01_account_owner.sql

    @Column(name = "sealed_declaration_hash")
    private String sealedDeclarationHash; // nullable — виж V21__m01_sealed_declaration_hash.sql

    @Column(name = "sealed_declaration_document")
    private byte[] sealedDeclarationDocument; // nullable — виж V22__m01_sealed_declaration_document.sql

    /** Извлечена от particulars_json самоличност (тип+идентификатор) — денормализирана
     * колона, синхронизирана от адаптера при всяко save(), само за да я носят partial unique
     * индексите за активни партиди (виж V23__m01_active_partida_uniqueness.sql); НЕ е част от
     * домейн модела {@link bg.bulnao.trbg.m01.domain.RegistryRecord}. Празен низ (не NULL) за
     * ЮЛ — виж {@link bg.bulnao.trbg.m01.domain.IdentityKey}. */
    @Column(name = "declarant_identifier_type", nullable = false, length = 32)
    private String declarantIdentifierType;

    @Column(name = "declarant_identifier", nullable = false, length = 64)
    private String declarantIdentifier;

    /** Огледално на declarant_identifier_type/declarant_identifier, но за възложителя
     * ({@code principal_json}) — NULL, когато партидата е безвъзмездна (principal липсва). */
    @Column(name = "principal_identifier_type", length = 32)
    private String principalIdentifierType;

    @Column(name = "principal_identifier", length = 64)
    private String principalIdentifier;

    /** Дата на последна промяна — винаги презаписана на текущия момент от адаптера при всяко
     * save(), не мутирана от домейн командите (виж V26__m01_last_modified_at.sql). Управлява
     * 6-месечния period за self-service заличаване по чл. 8, ал. 1 ЗППИ. */
    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;

    /** V56 — виж docs/deregistration.md. */
    @Column(name = "registered_at")
    private Instant registeredAt;

    @Column(name = "deregistered_at")
    private Instant deregisteredAt;

    @Column(name = "deregistration_reason")
    private String deregistrationReason;

    protected RegistryRecordEntity() {
    }

    public RegistryRecordEntity(UUID id, String entryType, String status, String registrationNumber,
                                 String deregistrationType, String particularsJson, String principalType,
                                 String principalJson, String policyAreasJson, String areaOfInterestJson,
                                 String draftActsJson, UUID accountId, String sealedDeclarationHash,
                                 byte[] sealedDeclarationDocument, String declarantIdentifierType,
                                 String declarantIdentifier, String principalIdentifierType,
                                 String principalIdentifier, Instant lastModifiedAt) {
        this.id = id;
        this.entryType = entryType;
        this.status = status;
        this.registrationNumber = registrationNumber;
        this.deregistrationType = deregistrationType;
        this.particularsJson = particularsJson;
        this.principalType = principalType;
        this.principalJson = principalJson;
        this.policyAreasJson = policyAreasJson;
        this.areaOfInterestJson = areaOfInterestJson;
        this.draftActsJson = draftActsJson;
        this.accountId = accountId;
        this.sealedDeclarationHash = sealedDeclarationHash;
        this.sealedDeclarationDocument = sealedDeclarationDocument;
        this.declarantIdentifierType = declarantIdentifierType;
        this.declarantIdentifier = declarantIdentifier;
        this.principalIdentifierType = principalIdentifierType;
        this.principalIdentifier = principalIdentifier;
        this.lastModifiedAt = lastModifiedAt;
    }

    public UUID getId() { return id; }
    public String getEntryType() { return entryType; }
    public String getStatus() { return status; }
    public String getRegistrationNumber() { return registrationNumber; }
    public String getDeregistrationType() { return deregistrationType; }
    public String getParticularsJson() { return particularsJson; }
    public String getPrincipalType() { return principalType; }
    public String getPrincipalJson() { return principalJson; }
    public String getPolicyAreasJson() { return policyAreasJson; }
    public String getAreaOfInterestJson() { return areaOfInterestJson; }
    public String getDraftActsJson() { return draftActsJson; }
    public UUID getAccountId() { return accountId; }
    public String getSealedDeclarationHash() { return sealedDeclarationHash; }
    public byte[] getSealedDeclarationDocument() { return sealedDeclarationDocument; }
    public Instant getLastModifiedAt() { return lastModifiedAt; }
    public Instant getRegisteredAt() { return registeredAt; }
    public Instant getDeregisteredAt() { return deregisteredAt; }
    public String getDeregistrationReason() { return deregistrationReason; }

    RegistryRecordEntity withLifecycle(Instant registeredAt, Instant deregisteredAt, String deregistrationReason) {
        this.registeredAt = registeredAt;
        this.deregisteredAt = deregisteredAt;
        this.deregistrationReason = deregistrationReason;
        return this;
    }
}
