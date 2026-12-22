package bg.bulnao.trbg.m10.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m10.domain.Notification;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.domain.NotificationTarget;

import java.util.Map;
import java.util.Optional;

/**
 * Изпращане на изходящо съобщение (раздел 4.10 от архитектурния документ).
 * Никога не хвърля изключение при неуспешна доставка или липсващ шаблон —
 * {@link Notification#status()} носи резултата, за да не блокира операцията, предизвикала
 * уведомлението (напр. М03.requestCorrections). INTERNAL_INBOX е SENT веднага; EMAIL
 * се връщат като PENDING и се доставят асинхронно след commit на текущата транзакция.
 */
public interface SendNotification {

    Notification sendUsingTemplate(Optional<NotificationTarget> target, NotificationChannel channel,
                                    Optional<String> recipientAddress, String templateCode,
                                    Map<String, String> params, Actor actor);

    /** Извънредно съобщение без шаблон. */
    Notification sendRaw(Optional<NotificationTarget> target, NotificationChannel channel,
                          Optional<String> recipientAddress, String subject, String body, Actor actor);
}
