package bg.bulnao.trbg.config;

import tools.jackson.core.exc.StreamConstraintsException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import static org.assertj.core.api.Assertions.assertThat;

/** Покрива само разграничението "файлът е твърде голям" срещу "обикновено невалиден
 * JSON" — виж {@code ApiExceptionHandler#isTooLarge}. */
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void oversized_json_string_gets_a_file_size_message() {
        StreamConstraintsException cause = new StreamConstraintsException(
                "String value length (20051112) exceeds the maximum allowed (20000000)");
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("parse error", cause, null);

        ResponseEntity<ApiExceptionHandler.ErrorResponse> response = handler.handleUnreadableMessage(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("голям");
    }

    @Test
    void other_malformed_json_gets_a_generic_message() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("parse error", (org.springframework.http.HttpInputMessage) null);

        ResponseEntity<ApiExceptionHandler.ErrorResponse> response = handler.handleUnreadableMessage(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).doesNotContain("голям");
    }

    @Test
    void english_library_messages_do_not_reach_the_user() {
        assertThat(handler.handleIllegalArgument(new IllegalArgumentException("Invalid UUID string: x")).getBody().message())
                .isEqualTo("Невалидни данни в заявката.");
    }

    private record Form(@jakarta.validation.constraints.NotBlank String email,
                        @jakarta.validation.constraints.Size(max = 3) String givenName) {
    }

    /** Истинският Hibernate Validator с английски Locale — ValidationMessages.properties трябва да надделее. */
    @Test
    void standard_validation_messages_are_in_bulgarian() throws Exception {
        java.util.Locale before = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.ENGLISH);
        try (var validator = new org.springframework.validation.beanvalidation.LocalValidatorFactoryBean()) {
            validator.afterPropertiesSet();
            var result = new org.springframework.validation.BeanPropertyBindingResult(new Form("", "дълго"), "form");
            validator.validate(result.getTarget(), result);
            var parameter = new org.springframework.core.MethodParameter(Object.class.getMethod("equals", Object.class), 0);
            String message = handler.handleValidationException(
                    new org.springframework.web.bind.MethodArgumentNotValidException(parameter, result)).getBody().message();
            assertThat(message).contains("Е-поща — полето е задължително")
                    .contains("Собствено име — дължината трябва да е между 0 и 3").doesNotContain("must");
        } finally {
            java.util.Locale.setDefault(before);
        }
    }

    @Test
    void expired_correction_window_is_a_409_not_a_400() {
        var ex = new bg.bulnao.trbg.m04.domain.CorrectionWindowExpiredException(
                "Изтекъл е 3-дневният срок за корекция на среща СР-2026-000123.");

        ResponseEntity<ApiExceptionHandler.ErrorResponse> response = handler.handleCorrectionWindowExpired(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().message()).contains("3-дневният срок");
    }

    @Test
    void illegal_argument_from_a_value_object_becomes_a_400_not_a_500() {
        IllegalArgumentException ex = new IllegalArgumentException("Невалиден формат на номер на среща: x");

        ResponseEntity<ApiExceptionHandler.ErrorResponse> response = handler.handleIllegalArgument(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("Невалиден формат на номер на среща: x");
    }
}
