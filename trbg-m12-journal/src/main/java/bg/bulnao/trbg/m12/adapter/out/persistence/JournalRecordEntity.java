package bg.bulnao.trbg.m12.adapter.out.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA проекция на {@link bg.bulnao.trbg.m12.domain.JournalRecord}.
 * {@code sequenceNo} е техническа, монотонно растяща подредба на записите
 * (независима от {@code occurredAt}, който на теория може да съвпадне при два записа) —
 * използва се само за детерминирано подреждане при четене на веригата.
 */
@Entity
@Table(name = "journal_entry")
public class JournalRecordEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "sequence_no", insertable = false, updatable = false)
    private Long sequenceNo;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 128)
    private String eventType;

    // json, НЕ jsonb — jsonb канонизира (премахва whitespace, пренарежда ключове),
    // а хеш-веригата (HashChain) трябва да прехешира точно същия текст, който е бил
    // хеширан при запис (V39). Колоната не стига: с @JdbcTypeCode(SqlTypes.JSON)
    // Hibernate подава параметъра като jsonb и текстът се канонизира преди да стигне
    // до нея. Затова — обикновен низ, преобразуван направо до json.
    @ColumnTransformer(write = "cast(? as json)")
    @Column(name = "payload_json", nullable = false, updatable = false, columnDefinition = "json")
    private String payloadJson;

    @Column(name = "actor_type", nullable = false, updatable = false, length = 16)
    private String actorType;

    @Column(name = "actor_identifier", nullable = false, updatable = false, length = 256)
    private String actorIdentifier;

    @Column(name = "actor_role", updatable = false, length = 64)
    private String actorRole;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "timestamp_at", nullable = false, updatable = false)
    private Instant timestampAt;

    @Column(name = "timestamp_issuer", nullable = false, updatable = false, length = 256)
    private String timestampIssuer;

    @Column(name = "timestamp_token", updatable = false)
    private byte[] timestampToken;

    @Column(name = "previous_hash", updatable = false, length = 64)
    private String previousHash;

    @Column(name = "hash", nullable = false, updatable = false, length = 64)
    private String hash;

    protected JournalRecordEntity() {
        // за JPA
    }

    public JournalRecordEntity(UUID id, UUID aggregateId, String eventType, String payloadJson,
                                String actorType, String actorIdentifier, String actorRole,
                                Instant occurredAt, Instant timestampAt, String timestampIssuer, byte[] timestampToken,
                                String previousHash, String hash) {
        this.id = id;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payloadJson = payloadJson;
        this.actorType = actorType;
        this.actorIdentifier = actorIdentifier;
        this.actorRole = actorRole;
        this.occurredAt = occurredAt;
        this.timestampAt = timestampAt;
        this.timestampIssuer = timestampIssuer;
        this.timestampToken = timestampToken;
        this.previousHash = previousHash;
        this.hash = hash;
    }

    public UUID getId() { return id; }
    public Long getSequenceNo() { return sequenceNo; }
    public UUID getAggregateId() { return aggregateId; }
    public String getEventType() { return eventType; }
    public String getPayloadJson() { return payloadJson; }
    public String getActorType() { return actorType; }
    public String getActorIdentifier() { return actorIdentifier; }
    public String getActorRole() { return actorRole; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getTimestampAt() { return timestampAt; }
    public String getTimestampIssuer() { return timestampIssuer; }
    public byte[] getTimestampToken() { return timestampToken; }
    public String getPreviousHash() { return previousHash; }
    public String getHash() { return hash; }
}
