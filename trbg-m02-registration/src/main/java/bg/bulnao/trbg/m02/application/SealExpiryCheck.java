package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Предупреждава, когато сертификатът на електронния печат изтича до 30 дни или вече е изтекъл — подпечатването
 * не спира, но документите се показват с невалиден печат. В лога при старт и всеки понеделник; в понеделник и
 * като съобщение до администраторите.
 */
@Component
class SealExpiryCheck {

    private static final Logger log = LoggerFactory.getLogger(SealExpiryCheck.class);
    private static final Duration WARN_BEFORE = Duration.ofDays(30);
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy 'г.'").withZone(ZoneId.of("Europe/Sofia"));

    private final SealCertificateProvider provider;
    private final SendNotification sendNotification;

    SealExpiryCheck(SealCertificateProvider provider, SendNotification sendNotification) {
        this.provider = provider;
        this.sendNotification = sendNotification;
    }

    @PostConstruct
    void atStartup() {
        warning(provider.certificate().getNotAfter().toInstant(), Instant.now()).ifPresent(log::error);
    }

    @Scheduled(cron = "0 0 8 * * MON")
    void weekly() {
        warning(provider.certificate().getNotAfter().toInstant(), Instant.now()).ifPresent(text -> {
            log.error(text);
            sendNotification.sendRaw(Optional.of(new NotificationTarget.ForRole(Actor.Role.ADMINISTRATOR)),
                    NotificationChannel.INTERNAL_INBOX, Optional.empty(), "Сертификат на електронния печат", text,
                    Actor.AutomatedSystem.TRBG);
        });
    }

    static Optional<String> warning(Instant notAfter, Instant now) {
        if (notAfter.isAfter(now.plus(WARN_BEFORE))) {
            return Optional.empty();
        }
        return Optional.of((notAfter.isAfter(now) ? "Сертификатът на електронния печат изтича на "
                : "Сертификатът на електронния печат е изтекъл на ") + DATE.format(notAfter)
                + " Подменете го (TRBG_SEAL_KEYSTORE_PATH) — след изтичането декларациите и удостоверенията са с невалиден печат.");
    }
}
