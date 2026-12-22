-- M10: шаблони за уведомленията по партида (М01) — вътрешна кутия + е-писмо до
-- декларирания адрес. Виж docs/email-notifications.md. ON CONFLICT запазва ръчно
-- редактиран текст, обновява само описанието и позволените полета.

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('REGISTRY_RECORD_REGISTERED', 1,
        'Партидата Ви е вписана под № {{registrationNumber}}',
        'Уважаеми/а {{name}},

партидата Ви е вписана в Регистъра за прозрачност под № {{registrationNumber}}.

Публичен запис: {{registryUrl}}
Удостоверение за вписване можете да издадете от профила си: {{accountUrl}}',
        'Вписване на партида — към вътрешната кутия на партидата и към декларирания е-адрес.',
        'name,registrationNumber,registryUrl,accountUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('REGISTRY_RECORD_DEREGISTERED_BY_REQUEST', 1,
        'Партида № {{registrationNumber}} е заличена по Ваше заявление',
        'Уважаеми/а {{name}},

партида № {{registrationNumber}} е заличена от Регистъра за прозрачност по Ваше заявление.',
        'Заличаване на партида по заявление на представителя — към вътрешната кутия и към декларирания е-адрес.',
        'name,registrationNumber')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('REGISTRY_RECORD_DEREGISTERED_OFFICIALLY', 1,
        'Партида № {{registrationNumber}} е служебно заличена',
        'Уважаеми/а {{name}},

партида № {{registrationNumber}} е служебно заличена от Регистъра за прозрачност.
Основание: {{reason}}',
        'Служебно заличаване на партида (от служител или при равнение с външни регистри) — към вътрешната кутия и към декларирания е-адрес.',
        'name,registrationNumber,reason')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('REGISTRY_RECORD_SUBMISSION_DELETED', 1,
        'Заявените данни са заличени',
        'Уважаеми/а {{name}},

заявените от Вас данни за вписване в Регистъра за прозрачност са заличени, защото указанията за отстраняване на нередовности не бяха изпълнени в 7-дневния срок (чл. 7, ал. 3 от Наредбата).
Основание: {{reason}}

Можете да подадете заявление за вписване отново.',
        'Служебно заличаване на заявените данни при неизпълнени в срок указания (чл. 7, ал. 3) — към вътрешната кутия и към декларирания е-адрес.',
        'name,reason')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
