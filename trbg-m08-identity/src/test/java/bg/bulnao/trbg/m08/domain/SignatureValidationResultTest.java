package bg.bulnao.trbg.m08.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureValidationResultTest {

    @Test
    void valid_result_has_no_failure_reason() {
        var result = SignatureValidationResult.valid("signer-1", Instant.now());

        assertThat(result.valid()).isTrue();
        assertThat(result.failureReasonOptional()).isEmpty();
    }

    @Test
    void invalid_result_carries_reason() {
        var result = SignatureValidationResult.invalid("signer-1", Instant.now(), "изтекъл сертификат");

        assertThat(result.valid()).isFalse();
        assertThat(result.failureReasonOptional()).contains("изтекъл сертификат");
    }
}
