-- M10: каталог на шаблоните на съобщенията — описание (кога се праща) и позволените
-- плейсхолдъри ({{име}}), по които се проверява всяка редакция от ADMINISTRATOR.
-- Описанието и позволените полета се определят от кода (миграция), не се редактират от UI —
-- само темата и текстът. Виж docs/email-notifications.md.

ALTER TABLE notification_template ADD COLUMN description TEXT;
-- Имена на позволените плейсхолдъри, разделени със запетая (без {{ }}).
ALTER TABLE notification_template ADD COLUMN allowed_params TEXT NOT NULL DEFAULT '';

-- ON CONFLICT: ако шаблон с този код вече е създаден ръчно, текстът му се запазва —
-- обновяват се само описанието и позволените полета.
INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('CORRECTIONS_REQUESTED', 1,
        'Указания за отстраняване на нередовности',
        'Уважаеми представителю на интереси, партидата Ви изисква отстраняване на нередовности в 7-дневен срок (чл. 7, ал. 2 от Наредбата): {{instructions}}',
        'Указания за отстраняване на нередовности (чл. 7, ал. 2) — към вътрешната кутия на партидата и към декларирания е-адрес, когато служител даде указания.',
        'instructions')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;

INSERT INTO notification_template (code, version, subject_template, body_template, description, allowed_params)
VALUES ('INSTITUTION_ADMIN_REJECTED', 1,
        'Отказана заявка за администратор на институция по чл. 5',
        'Уважаеми/а {{fullName}}, заявката Ви за администратор на институция по чл. 5 беше отказана. Мотиви: {{reason}}',
        'Отказ на заявка за администратор на институция по чл. 5 — към е-адреса на заявителя, когато ADMINISTRATOR откаже регистрацията.',
        'fullName,reason')
ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description, allowed_params = EXCLUDED.allowed_params;
