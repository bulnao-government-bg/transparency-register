package bg.bulnao.trbg.m08.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Резултат от валидиране на КЕП по доверителните списъци на ЕС (eIDAS) —
 * проверка на квалифицирания статут на удостоверението, интегритета на
 * документа и момента на подписване.
 */
public record SignatureValidationResult(boolean valid, String signerIdentity,
                                         Instant signingTime, String failureReason) {

    public SignatureValidationResult {
        Objects.requireNonNull(signerIdentity, "signerIdentity");
        Objects.requireNonNull(signingTime, "signingTime");
    }

    public static SignatureValidationResult valid(String signerIdentity, Instant signingTime) {
        return new SignatureValidationResult(true, signerIdentity, signingTime, null);
    }

    public static SignatureValidationResult invalid(String signerIdentity, Instant signingTime, String reason) {
        return new SignatureValidationResult(false, signerIdentity, signingTime, reason);
    }

    public Optional<String> failureReasonOptional() {
        return Optional.ofNullable(failureReason);
    }
}
