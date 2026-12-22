-- M10: известия по вътрешна роля (не само по партида) + per-акаунт "прочетено".
--
-- recipient_role: точно едно от (registry_record_id, recipient_role) е зададено за дадено
-- известие, никога и двете — виж NotificationTarget (домейн) javadoc-а. Пример: "нова партида
-- очаква преглед" отива до recipient_role=AUDIT_OFFICE_OFFICIAL, вижда се от всеки акаунт с
-- тази роля ИЛИ с ADMINISTRATOR (проверката е на ниво SecurityConfig/контролер, не тук).
--
-- notification_read: известието не принадлежи на един акаунт (партида може да е достъпна за
-- няколко акаунта — собственик + представители по самоличност), затова "прочетено" е отделна
-- таблица per (известие, акаунт), не колона в notification.

ALTER TABLE notification
    ADD COLUMN recipient_role VARCHAR(32);

CREATE INDEX idx_notification_recipient_role ON notification (recipient_role);

CREATE TABLE notification_read (
    notification_id UUID NOT NULL REFERENCES notification (id),
    account_id       UUID NOT NULL,
    read_at          TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (notification_id, account_id)
);
