package bg.bulnao.trbg.m10.adapter.out.messaging;

import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Реална доставка по е-поща през SMTP relay (spring-boot-starter-mail / {@link JavaMailSender}).
 * Активен само при {@code trbg.mail.enabled=true} — иначе се ползва {@link MockEmailSenderAdapter}.
 * SMTP данните идват от {@code spring.mail.*} (env {@code MAIL_HOST}/{@code MAIL_PORT}/…, виж
 * {@code docs/email-setup.md} и {@code .env.example}).
 *
 * <p>Плейн-текст писмо, UTF-8 (кирилица в темата/тялото). При провал вдига {@code RuntimeException}
 * — приложният слой ({@code NotificationService}) го поглъща и записва статус FAILED, за да не
 * блокира операцията, предизвикала уведомлението (деградиран режим).
 */
@Component
@ConditionalOnProperty(prefix = "trbg.mail", name = "enabled", havingValue = "true")
public class SmtpEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSenderAdapter.class);

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailSenderAdapter(
            JavaMailSender mailSender,
            @Value("${trbg.mail.from:Регистър за прозрачност <delovodstvo@bulnao.government.bg>}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(String toAddress, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(toAddress);
            helper.setSubject(subject);
            helper.setText(body, false);
            mailSender.send(message);
            log.info("Изпратена е-поща до {}: {}", toAddress, subject);
        } catch (MessagingException e) {
            // MailException (от mailSender.send) вече е RuntimeException — оставяме я. Тук
            // пренасяме само проверените MessagingException-и от изграждането на писмото.
            throw new RuntimeException("Неуспешно изпращане на е-поща до " + toAddress + ": " + e.getMessage(), e);
        }
    }
}
