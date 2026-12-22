package bg.bulnao.trbg.m10.adapter.out.messaging;

import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SmtpEmailSenderAdapterTest {

    /** Истински JavaMailSenderImpl само за да построи реален MimeMessage; send() е mock-нат. */
    private JavaMailSenderImpl realSenderForMimeMessage() {
        JavaMailSenderImpl impl = new JavaMailSenderImpl();
        impl.setJavaMailProperties(new Properties());
        return impl;
    }

    @Test
    void builds_utf8_plaintext_message_and_sends() throws Exception {
        JavaMailSenderImpl helper = realSenderForMimeMessage();
        var mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(i -> helper.createMimeMessage());

        var adapter = new SmtpEmailSenderAdapter(mailSender, "Регистър <no-reply@example.bg>");
        adapter.send("получател@example.bg", "Указания за нередовности", "Тяло на кирилица");

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        MimeMessage sent = captor.getValue();
        sent.saveChanges();
        assertThat(sent.getSubject()).isEqualTo("Указания за нередовности");
        assertThat(sent.getRecipients(Message.RecipientType.TO)[0].toString()).isEqualTo("получател@example.bg");
        assertThat(sent.getFrom()[0].toString()).contains("no-reply@example.bg");
        assertThat(sent.getContentType().toLowerCase()).contains("utf-8");
    }

    @Test
    void propagates_send_failure_as_runtime_exception() {
        JavaMailSenderImpl helper = realSenderForMimeMessage();
        var mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(i -> helper.createMimeMessage());
        doThrow(new MailSendException("relay недостъпен")).when(mailSender).send(any(MimeMessage.class));

        var adapter = new SmtpEmailSenderAdapter(mailSender, "x@example.bg");

        assertThatThrownBy(() -> adapter.send("y@example.bg", "тема", "тяло"))
                .isInstanceOf(RuntimeException.class);
    }
}
