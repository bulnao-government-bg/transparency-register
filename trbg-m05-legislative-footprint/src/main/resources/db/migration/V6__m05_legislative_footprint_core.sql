-- M05: Законодателен отпечатък
-- Нормативно основание: чл. 9 ЗППИ; чл. 11 от Наредбата.
--
-- draft_act е материализирана проекция на проект на акт с връзките му към
-- срещите от М04 (linked_meeting_numbers_json) — историята живее изцяло в
-- journal_entry (М12, V1).

CREATE TABLE draft_act (
    id                              UUID PRIMARY KEY,
    national_assembly_signature     VARCHAR(64),
    pok_consultation_number         VARCHAR(64),
    publication_url                 TEXT NOT NULL,
    linked_meeting_numbers_json     JSONB NOT NULL,
    CONSTRAINT chk_draft_act_has_identifier
        CHECK (national_assembly_signature IS NOT NULL OR pok_consultation_number IS NOT NULL)
);

CREATE INDEX idx_draft_act_ns_signature ON draft_act (national_assembly_signature);
CREATE INDEX idx_draft_act_pok_number ON draft_act (pok_consultation_number);
