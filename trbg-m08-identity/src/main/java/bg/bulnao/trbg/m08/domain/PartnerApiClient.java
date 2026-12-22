package bg.bulnao.trbg.m08.domain;

import bg.bulnao.trbg.kernel.DomainException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Партньорски API клиент (OAuth2 client-credentials) на орган/лице по чл. 5 —
 * точно един на институция. Автентикира машина-към-машина заявки към
 * {@code /api/v1/partner/**}. Виж {@code docs/adr/ADR-0003-auth-planes.md}.
 *
 * <p>{@code secretHash} е bcrypt hash — plain тайната съществува само в момента
 * на създаване/ротация и се връща веднъж на извикващия INSTITUTION_ADMIN.
 */
public record PartnerApiClient(UUID id, String clientId, String secretHash, String authorityBodyCode,
                                boolean active, Instant createdAt, String createdBy, Instant secretRotatedAt,
                                Optional<Instant> lastUsedAt) {

    private static final SecureRandom RANDOM = new SecureRandom();

    public PartnerApiClient {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(secretHash, "secretHash");
        Objects.requireNonNull(authorityBodyCode, "authorityBodyCode");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(secretRotatedAt, "secretRotatedAt");
        Objects.requireNonNull(lastUsedAt, "lastUsedAt");
    }

    /** Нов клиент — {@code secretHash} се подава вече хеширан от application слоя. */
    public static PartnerApiClient provision(String authorityBodyCode, String secretHash, String createdBy, Instant now) {
        if (authorityBodyCode == null || authorityBodyCode.isBlank()) {
            throw new DomainException("Липсва код на органа по чл. 5.");
        }
        return new PartnerApiClient(UUID.randomUUID(), generateClientId(authorityBodyCode), secretHash,
                authorityBodyCode, true, now, createdBy, now, Optional.empty());
    }

    public static PartnerApiClient restore(UUID id, String clientId, String secretHash, String authorityBodyCode,
                                            boolean active, Instant createdAt, String createdBy, Instant secretRotatedAt,
                                            Optional<Instant> lastUsedAt) {
        return new PartnerApiClient(id, clientId, secretHash, authorityBodyCode, active, createdAt, createdBy,
                secretRotatedAt, lastUsedAt);
    }

    public PartnerApiClient withRotatedSecret(String newSecretHash, Instant now) {
        return new PartnerApiClient(id, clientId, newSecretHash, authorityBodyCode, active, createdAt, createdBy, now,
                lastUsedAt);
    }

    public PartnerApiClient withActive(boolean value) {
        return new PartnerApiClient(id, clientId, secretHash, authorityBodyCode, value, createdAt, createdBy,
                secretRotatedAt, lastUsedAt);
    }

    /** Случайна тайна (32 байта, URL-safe base64) — генерира се в application слоя, хешира се преди запис. */
    public static String generateSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String generateClientId(String authorityBodyCode) {
        byte[] bytes = new byte[6];
        RANDOM.nextBytes(bytes);
        return "org-" + authorityBodyCode + "-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
