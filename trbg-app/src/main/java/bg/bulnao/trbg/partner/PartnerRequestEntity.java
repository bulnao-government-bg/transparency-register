package bg.bulnao.trbg.partner;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Запис за партньорска POST заявка — за дедупликация по {@code Idempotency-Key}
 * (в рамките на един клиент, {@code uq_partner_request_key}) и per-request одит на
 * операторската референция. Виж {@code docs/adr/ADR-0003-auth-planes.md}.
 *
 * <p>Редът се вмъква в „резервирано" състояние ({@code responseStatus == 0}) ПРЕДИ
 * действието да се изпълни — така UNIQUE constraint-ът е мутекс срещу два едновременни
 * първи опита. След успешно действие редът се допълва с реалния отговор
 * ({@link #complete}); при провалено действие се изтрива и ключът може да се преизползва.
 */
@Entity
@Table(name = "partner_request")
class PartnerRequestEntity {

    /** {@code responseStatus} докато действието още не е завършило. */
    static final int PENDING = 0;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "client_id", nullable = false, updatable = false, length = 64)
    private String clientId;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 200)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "response_status", nullable = false)
    private int responseStatus;

    @Column(name = "response_body", nullable = false, columnDefinition = "text")
    private String responseBody;

    @Column(name = "operator_reference", updatable = false, length = 128)
    private String operatorReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PartnerRequestEntity() {
    }

    private PartnerRequestEntity(String clientId, String idempotencyKey, String requestHash, int responseStatus,
                                 String responseBody, String operatorReference, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
        this.operatorReference = operatorReference;
        this.createdAt = createdAt;
    }

    /** Резервира ключа преди изпълнение на действието. */
    static PartnerRequestEntity pending(String clientId, String idempotencyKey, String requestHash,
                                        String operatorReference, Instant now) {
        return new PartnerRequestEntity(clientId, idempotencyKey, requestHash, PENDING, "", operatorReference, now);
    }

    void complete(int responseStatus, String responseBody) {
        this.responseStatus = responseStatus;
        this.responseBody = responseBody;
    }

    boolean isPending() {
        return responseStatus == PENDING;
    }

    String getClientId() { return clientId; }
    String getIdempotencyKey() { return idempotencyKey; }
    String getRequestHash() { return requestHash; }
    int getResponseStatus() { return responseStatus; }
    String getResponseBody() { return responseBody; }
}
