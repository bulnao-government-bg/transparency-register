-- M02: Вписване и промени (самообслужване) — декларация по чл. 5, ал. 7 от Наредбата
-- Пази се всяко подаване (включително отхвърлените заради невалиден подпис) —
-- доказателствена стойност, чл. 12 НОИИСРЕАУ.

CREATE TABLE declaration (
    id                          UUID PRIMARY KEY,
    registry_record_id          UUID NOT NULL,
    declarant_full_name         VARCHAR(256) NOT NULL,
    declarant_national_id       VARCHAR(32) NOT NULL,
    capacity                    VARCHAR(32) NOT NULL,
    signature_format            VARCHAR(16) NOT NULL,
    signature_valid              BOOLEAN NOT NULL,
    signer_identity              VARCHAR(256),
    signing_time                 TIMESTAMPTZ,
    failure_reason                VARCHAR(512),
    submitted_at                  TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_declaration_registry_record ON declaration (registry_record_id);
