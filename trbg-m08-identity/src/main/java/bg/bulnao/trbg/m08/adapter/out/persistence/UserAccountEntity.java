package bg.bulnao.trbg.m08.adapter.out.persistence;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_account")
public class UserAccountEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "username", nullable = false, unique = true, length = 128)
    private String username;

    @Column(name = "role", nullable = false, length = 64)
    private String role;

    @Column(name = "person_identifier", length = 64)
    private String personIdentifier;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "authority_body_code", length = 64)
    private String authorityBodyCode;

    @Column(name = "registration_status", nullable = false, length = 32)
    private String registrationStatus;

    /** Заповед за упълномощаване от органа по чл. 5 (PDF) — само за чакащи INSTITUTION_ADMIN заявки. */
    @Column(name = "authorization_order_document")
    private byte[] authorizationOrderDocument;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "email", length = 320)
    private String email;

    protected UserAccountEntity() {
    }

    public UserAccountEntity(UUID id, String username, String role, String personIdentifier,
                              String fullName, boolean active, Instant createdAt, String authorityBodyCode,
                              String registrationStatus, byte[] authorizationOrderDocument, String rejectionReason,
                              String email) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.personIdentifier = personIdentifier;
        this.fullName = fullName;
        this.active = active;
        this.createdAt = createdAt;
        this.authorityBodyCode = authorityBodyCode;
        this.registrationStatus = registrationStatus;
        this.authorizationOrderDocument = authorizationOrderDocument;
        this.rejectionReason = rejectionReason;
        this.email = email;
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getPersonIdentifier() { return personIdentifier; }
    public String getFullName() { return fullName; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public String getAuthorityBodyCode() { return authorityBodyCode; }
    public String getRegistrationStatus() { return registrationStatus; }
    public byte[] getAuthorizationOrderDocument() { return authorizationOrderDocument; }
    public String getRejectionReason() { return rejectionReason; }
    public String getEmail() { return email; }
}
