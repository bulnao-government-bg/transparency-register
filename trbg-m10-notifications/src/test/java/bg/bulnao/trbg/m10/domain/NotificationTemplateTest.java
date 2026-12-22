package bg.bulnao.trbg.m10.domain;

import bg.bulnao.trbg.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationTemplateTest {

    private final NotificationTemplate template = new NotificationTemplate("MEETING_REGISTERED", 3, "Т", "Т",
            Optional.of("описание"), List.of("meetingNumber", "topic"));

    @Test
    void valid_edit_creates_next_version_and_keeps_catalog_fields() {
        NotificationTemplate next = template.nextVersion("Среща {{meetingNumber}}", "Тема: {{ topic }}\nКрай");

        assertThat(next.version()).isEqualTo(4);
        assertThat(next.allowedParams()).containsExactly("meetingNumber", "topic");
        assertThat(next.description()).contains("описание");
    }

    @Test
    void unknown_placeholder_is_rejected() {
        assertThatThrownBy(() -> template.nextVersion("Среща {{meetingNumbr}}", "Текст"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("{{meetingNumbr}}")
                .hasMessageContaining("{{meetingNumber}}");
    }

    @Test
    void blank_or_multiline_subject_is_rejected() {
        assertThatThrownBy(() -> template.nextVersion(" ", "Текст")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> template.nextVersion("Тема", "")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> template.nextVersion("Тема\nвтори ред", "Текст")).isInstanceOf(DomainException.class);
    }
}
