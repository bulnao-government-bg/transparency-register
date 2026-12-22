-- M10: шаблон за е-писмото при одобрена заявка за администратор на институция по чл. 5
-- (огледално на INSTITUTION_ADMIN_REJECTED от V49). Виж docs/email-notifications.md.

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('INSTITUTION_ADMIN_APPROVED', 1,
        'Одобрена заявка за администратор на институция по чл. 5',
        'Уважаеми/а {{fullName}},

заявката Ви за администратор на институция по чл. 5 за „{{institution}}" е одобрена.

Вече можете да влезете в профила си: {{accountUrl}}
Оттам вписвате срещи с представители на интереси и създавате служители, които да ги вписват от името на институцията.',
        'Одобрение на заявка за администратор на институция по чл. 5 — към е-адреса на заявителя, когато ADMINISTRATOR одобри регистрацията.',
        'fullName,institution,accountUrl')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
