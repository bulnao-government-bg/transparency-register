-- M10: шаблони за обвързване/разкачане на среща с проект на акт (М05, чл. 11, ал. 2 от
-- Наредбата) — към присъствалите на срещата с е-адрес и към партидите на вписаните
-- представители на интереси (същите получатели като при срещата, V52). Виж docs/email-notifications.md.

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DRAFT_ACT_LINKED', 1,
        'Среща № {{meetingNumber}} е обвързана с проект на акт',
        'Здравейте,

среща № {{meetingNumber}} от {{meetingDate}} с {{institution}}, на която сте посочени като присъствал, е обвързана с проект на нормативен акт (законодателна следа, чл. 11, ал. 2 от Наредбата):

Проект на акт: {{actTitle}}
Публикация: {{actUrl}}

Законодателна следа: {{footprintUrl}}
Среща: {{meetingUrl}}',
        'Обвързване на среща с проект на акт — към присъствалите на срещата с е-адрес и към партидите им.',
        'meetingNumber,meetingDate,institution,topic,draftAct,meetingUrl,actTitle,actUrl,footprintUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('DRAFT_ACT_UNLINKED', 1,
        'Среща № {{meetingNumber}} е разкачена от проект на акт',
        'Здравейте,

среща № {{meetingNumber}} от {{meetingDate}} с {{institution}}, на която сте посочени като присъствал, вече не е обвързана с проект на акт „{{actTitle}}".

Среща: {{meetingUrl}}',
        'Разкачане на среща от проект на акт — към присъствалите на срещата с е-адрес и към партидите им.',
        'meetingNumber,meetingDate,institution,topic,draftAct,meetingUrl,actTitle,actUrl,footprintUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
