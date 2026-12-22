-- M10: Уведомления и съобщения
-- Нормативно основание: чл. 7, ал. 2-3, чл. 11, ал. 2 от Наредбата; чл. 17, ал. 1, т. 1 ЗППИ.

CREATE TABLE notification (
    id                     UUID PRIMARY KEY,
    registry_record_id     UUID,
    channel                VARCHAR(32) NOT NULL,
    recipient_address      VARCHAR(255),
    template_code          VARCHAR(64),
    subject                TEXT NOT NULL,
    body                   TEXT NOT NULL,
    sent_at                TIMESTAMPTZ NOT NULL,
    status                 VARCHAR(16) NOT NULL,
    failure_reason         TEXT
);

CREATE INDEX idx_notification_registry_record_id ON notification (registry_record_id);

-- Текуща версия на шаблоните на съобщенията; историята на предходните версии
-- се извежда от журнала на М12 (TemplateUpdated), не от отделна таблица тук.
CREATE TABLE notification_template (
    code               VARCHAR(64) PRIMARY KEY,
    version            INTEGER NOT NULL,
    subject_template   TEXT NOT NULL,
    body_template       TEXT NOT NULL
);
