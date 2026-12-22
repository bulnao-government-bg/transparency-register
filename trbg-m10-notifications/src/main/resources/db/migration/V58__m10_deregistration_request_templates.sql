-- M10: шаблони за заявлението за заличаване по чл. 16, ал. 1 ЗППИ (М02, docs/deregistration.md).
-- Вътрешна кутия на партидата + е-писмо до декларирания адрес; ескалацията — до ADMINISTRATOR
-- (вътрешна кутия по роля + е-писмо до trbg.review.escalation-to, ако е зададен).
-- ON CONFLICT запазва ръчно редактиран текст, обновява само описанието и позволените полета.

-- Заличаване по заявление: добавя датата на заличаване, без да презаписва евентуално редактиран текст.
UPDATE notification_template
SET body_template  = body_template || '

Дата на заличаване: {{deregisteredAt}}. Данните по партидата остават публично достъпни като заличени 5 години (чл. 16, ал. 2 ЗППИ).',
    allowed_params = 'name,registrationNumber,deregisteredAt'
WHERE code = 'REGISTRY_RECORD_DEREGISTERED_BY_REQUEST';

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DEREGISTRATION_REQUEST_UNDER_REVIEW', 1,
        'Заявлението за заличаване на партида № {{registrationNumber}} е в процес на проверка',
        'Уважаеми/а {{name}},

заявлението Ви за заличаване на вписването по партида № {{registrationNumber}} е прието и е в процес на проверка от длъжностно лице. До решението вписването остава непроменено.',
        'Заявление за заличаване отива при длъжностно лице (упълномощено лице, начин на представляване, повторно подаване).',
        'name,registrationNumber')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DEREGISTRATION_CORRECTIONS_REQUESTED', 1,
        'Указания по заявлението за заличаване на партида № {{registrationNumber}}',
        'Уважаеми/а {{name}},

по заявлението Ви за заличаване на вписването по партида № {{registrationNumber}} са дадени указания за отстраняване на нередовности:

{{instructions}}

Срок: {{deadline}}. Ако нередовностите не бъдат отстранени в срок, заявлението отпада, а вписването остава.',
        'Длъжностно лице дава указания по заявление за заличаване.',
        'name,registrationNumber,instructions,deadline')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DEREGISTRATION_CORRECTIONS_DEADLINE_REMINDER', 1,
        'Изтича срокът по заявлението за заличаване на партида № {{registrationNumber}}',
        'Уважаеми/а {{name}},

напомняме, че срокът за отстраняване на нередовностите по заявлението Ви за заличаване на партида № {{registrationNumber}} изтича на {{deadline}}. След срока заявлението отпада, а вписването остава.',
        'Напомняне 1–2 дни преди края на срока по указания към заявление за заличаване — нощна задача на М03.',
        'name,registrationNumber,deadline')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DEREGISTRATION_REQUEST_EXPIRED', 1,
        'Заявлението за заличаване на партида № {{registrationNumber}} отпадна',
        'Уважаеми/а {{name}},

срокът за отстраняване на нередовностите по заявлението Ви за заличаване на партида № {{registrationNumber}} изтече. Заявлението отпадна; вписването остава. Можете да подадете ново заявление.',
        'Изтекъл срок по указания — заявлението за заличаване отпада (нощна задача на М03).',
        'name,registrationNumber')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DEREGISTRATION_REVIEW_OVERDUE', 1,
        'Просрочено заявление за заличаване — партида № {{registrationNumber}}',
        'Заявлението за заличаване по партида № {{registrationNumber}} ({{name}}) не е разгледано в 7-дневния срок, изтекъл на {{deadline}}. Заявлението е в работния списък на длъжностното лице.',
        'Ескалация: заявление за заличаване, неразгледано от длъжностно лице в 7-дневния срок — веднъж, към ADMINISTRATOR.',
        'name,registrationNumber,deadline')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
