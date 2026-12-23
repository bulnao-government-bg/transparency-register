package bg.bulnao.trbg.m08.port.out;

import java.time.Instant;
import java.util.UUID;

/** Ред от списъка на потребителите — без самата заповед (до няколко MB на заявка), само дали я има. */
public record UserAccountSummary(UUID id, String username, String role, String fullName, String personIdentifier,
                                 boolean active, String registrationStatus, String authorityBodyCode,
                                 Instant createdAt, boolean hasAuthorizationOrder, String rejectionReason) {
}
