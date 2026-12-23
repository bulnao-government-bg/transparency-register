package bg.bulnao.trbg.m10.adapter.out.messaging;

import bg.bulnao.trbg.m10.port.out.EmailSenderPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * Dev/тестова заглушка на SMTP доставка — само логва, не изпраща реално писмо.
 * Адрес, завършващ на "@fail.dev", хвърля изключение — за ръчно тестване на
 * деградиралия режим (уведомлението остава FAILED, операцията не блокира).
 *
 * <p>Активен по подразбиране; реалната SMTP доставка ({@link SmtpEmailSenderAdapter}) се
 * включва с {@code trbg.mail.enabled=true} (виж {@code docs/email-setup.md}).
 */
@Component
// Празен TRBG_MAIL_ENABLED= в .env също значи изключено; грешно изписана стойност спира стартирането.
@ConditionalOnExpression("{'', 'false'}.contains('${trbg.mail.enabled:false}'.trim().toLowerCase())")
public class MockEmailSenderAdapter implements EmailSenderPort {

    private static final Logger log = LoggerFactory.getLogger(MockEmailSenderAdapter.class);

    @Override
    public void send(String toAddress, String subject, String body) {
        if (toAddress.endsWith("@fail.dev")) {
            throw new RuntimeException("dev mock: симулиран отказ на SMTP доставчика за " + toAddress);
        }
        log.info("[dev mock e-поща] до {}: {}", toAddress, subject);
    }
}
