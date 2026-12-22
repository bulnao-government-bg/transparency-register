package bg.bulnao.trbg.m10.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m10.domain.NotificationTemplate;

import java.util.List;
import java.util.Optional;

/** Администриране на шаблоните на съобщенията от ADMINISTRATOR (раздел 4.10 от архитектурния документ). */
public interface ManageNotificationTemplates {

    /** Нова версия на съществуващ шаблон. Шаблони се създават само с миграция (те вървят с
     * кода, който ги праща), затова непознат код е грешка, не създаване. */
    NotificationTemplate update(String code, String subjectTemplate, String bodyTemplate, Actor actor);

    Optional<NotificationTemplate> findByCode(String code);

    List<NotificationTemplate> findAll();
}
