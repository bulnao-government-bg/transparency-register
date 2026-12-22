-- M10: шаблони за уведомленията по среща (М04, чл. 10 от Наредбата) — е-писмо до всеки
-- присъствал с е-адрес и до декларирания адрес на партидата на вписаните представители на
-- интереси, плюс вътрешната кутия на партидите. Само публични данни. Виж docs/email-notifications.md.

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('MEETING_REGISTERED', 1,
        'Вписана среща № {{meetingNumber}} с {{institution}}',
        'Здравейте,

в Регистъра за прозрачност е вписана среща, на която сте посочени като присъствал:

Среща № {{meetingNumber}} от {{meetingDate}}
Институция: {{institution}}
Тема: {{topic}}
Проект на акт: {{draftAct}}

Публичен запис: {{meetingUrl}}

Ако данните са неточни, свържете се с институцията — тя може да ги коригира в 3-дневен срок от вписването (чл. 10, ал. 3 от Наредбата).',
        'Вписана среща — към всички присъствали с е-адрес и към партидите на вписаните представители на интереси.',
        'meetingNumber,meetingDate,institution,topic,draftAct,meetingUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('MEETING_AMENDED', 1,
        'Коригирана среща № {{meetingNumber}} с {{institution}}',
        'Здравейте,

данните за среща № {{meetingNumber}}, на която сте посочени като присъствал, са коригирани. Актуални данни:

Дата: {{meetingDate}}
Институция: {{institution}}
Тема: {{topic}}
Проект на акт: {{draftAct}}

Публичен запис: {{meetingUrl}}',
        'Коригирана среща (3-дневен срок, чл. 10, ал. 3) — към настоящите присъствали с е-адрес и към партидите им.',
        'meetingNumber,meetingDate,institution,topic,draftAct,meetingUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('MEETING_ATTENDEE_REMOVED', 1,
        'Вече не сте вписан като присъствал на среща № {{meetingNumber}}',
        'Здравейте,

при корекция на среща № {{meetingNumber}} от {{meetingDate}} с {{institution}} вече не сте посочени като присъствал.

Публичен запис: {{meetingUrl}}',
        'Корекция на среща, при която присъствал е премахнат — към премахнатите е-адреси и партиди.',
        'meetingNumber,meetingDate,institution,topic,draftAct,meetingUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('MEETING_CANCELLED', 1,
        'Оттеглена среща № {{meetingNumber}} с {{institution}}',
        'Здравейте,

вписването на среща № {{meetingNumber}} от {{meetingDate}} с {{institution}}, на която бяхте посочени като присъствал, е оттеглено от институцията.
Мотиви: {{reason}}',
        'Оттеглена среща (3-дневен срок, чл. 10, ал. 3) — към присъствалите с е-адрес и към партидите им.',
        'meetingNumber,meetingDate,institution,topic,draftAct,reason')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
