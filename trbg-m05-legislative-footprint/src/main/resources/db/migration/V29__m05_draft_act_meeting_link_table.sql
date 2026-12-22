-- M05: заменя linked_meeting_numbers_json (JSONB масив в draft_act) с истинска many-to-many
-- свързваща таблица — draft_act (1) --- (N) draft_act_meeting_link (N) --- (1) среща (М04, по
-- meeting_number, не вътрешен id — М05 винаги реферира срещи по номер, никога по id, виж
-- DraftAct.linkedMeetingNumbers). linked_at се пази директно тук (не се извлича от журнала) —
-- нужен за 3-дневния прозорец за разкачане (DraftActService#unlink); NULL за връзки, мигрирани
-- от старата JSONB схема, чийто точен момент на свързване не е бил пазен никъде преди тази
-- миграция — не се измисля.

CREATE TABLE draft_act_meeting_link (
    draft_act_id    UUID NOT NULL REFERENCES draft_act (id),
    meeting_number  VARCHAR(32) NOT NULL,
    linked_at       TIMESTAMPTZ,
    PRIMARY KEY (draft_act_id, meeting_number)
);

CREATE INDEX idx_draft_act_meeting_link_meeting_number ON draft_act_meeting_link (meeting_number);

INSERT INTO draft_act_meeting_link (draft_act_id, meeting_number, linked_at)
SELECT d.id, elem, NULL
FROM draft_act d, jsonb_array_elements_text(d.linked_meeting_numbers_json -> 'items') AS elem;

ALTER TABLE draft_act DROP COLUMN linked_meeting_numbers_json;
