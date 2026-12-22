package bg.bulnao.trbg.m10.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification")
public class NotificationEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "registry_record_id", updatable = false)
    private UUID registryRecordId;

    /** Известие по вътрешна роля (виж {@code NotificationTarget.ForRole}) — точно едно от
     * {@code registryRecordId}/{@code recipientRole} е зададено, никога и двете. */
    @Column(name = "recipient_role", updatable = false, length = 32)
    private String recipientRole;

    @Column(name = "channel", nullable = false, updatable = false, length = 32)
    private String channel;

    @Column(name = "recipient_address", updatable = false)
    private String recipientAddress;

    @Column(name = "template_code", updatable = false, length = 64)
    private String templateCode;

    @Column(name = "subject", nullable = false, updatable = false)
    private String subject;

    @Column(name = "body", nullable = false, updatable = false)
    private String body;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    /** Единствените променливи колони — резултатът от асинхронната доставка (PENDING → SENT/FAILED). */
    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "failure_reason")
    private String failureReason;

    protected NotificationEntity() {
    }

    public NotificationEntity(UUID id, UUID registryRecordId, String recipientRole, String channel,
                               String recipientAddress, String templateCode, String subject, String body,
                               Instant sentAt, String status, String failureReason) {
        this.id = id;
        this.registryRecordId = registryRecordId;
        this.recipientRole = recipientRole;
        this.channel = channel;
        this.recipientAddress = recipientAddress;
        this.templateCode = templateCode;
        this.subject = subject;
        this.body = body;
        this.sentAt = sentAt;
        this.status = status;
        this.failureReason = failureReason;
    }

    public UUID getId() { return id; }
    public UUID getRegistryRecordId() { return registryRecordId; }
    public String getRecipientRole() { return recipientRole; }
    public String getChannel() { return channel; }
    public String getRecipientAddress() { return recipientAddress; }
    public String getTemplateCode() { return templateCode; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public Instant getSentAt() { return sentAt; }
    public String getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
}
