-- M04: Календар за срещи
-- Нормативно основание: чл. 8, ал. 5-6 ЗППИ; чл. 9-10 от Наредбата.
--
-- meeting е материализирана проекция на ТЕКУЩОТО (евентуално коригирано в
-- 3-дневния прозорец по чл. 10, ал. 3) състояние на срещата — историята живее
-- изцяло в journal_entry (М12, V1). Тази таблица НЕ Е append-only.

CREATE TABLE meeting (
    id                          UUID PRIMARY KEY,
    authority_body_code         VARCHAR(64) NOT NULL,
    meeting_number              VARCHAR(32) NOT NULL UNIQUE,
    previous_meeting_number     VARCHAR(32),
    meeting_date                DATE NOT NULL,
    official_attendees_json     JSONB NOT NULL,
    attendees_json               JSONB NOT NULL,
    topic                       TEXT NOT NULL,
    draft_act_reference_json    JSONB NOT NULL,
    desired_impact              TEXT
);

CREATE INDEX idx_meeting_authority_body_code ON meeting (authority_body_code);
CREATE INDEX idx_meeting_previous_meeting_number ON meeting (previous_meeting_number);

-- Уникален регистрационен номер на среща (чл. 10, ал. 2 от Наредбата) — монотонна
-- поредица, форматирана в приложението като "СР-{година}-{6 цифри}" (MeetingNumber.java).
CREATE SEQUENCE meeting_number_seq START WITH 1 INCREMENT BY 1;
