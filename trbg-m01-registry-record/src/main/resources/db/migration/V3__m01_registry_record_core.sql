-- M01: Регистрова партида (регистрово ядро)
-- Нормативно основание: чл. 12, 14, 16, ал. 2 ЗППИ; чл. 2, 5, 7, ал. 4, 8, ал. 4
-- от Наредбата; чл. 52б ЗЕУ; чл. 11-12 НОИИСРЕАУ.
--
-- registry_record е материализирана работна проекция на ТЕКУЩОТО състояние на
-- партидата (за да могат командните методи да заредят агрегата) — историята
-- живее изцяло в journal_entry (М12, V1). Тази таблица НЕ Е append-only.

CREATE TABLE registry_record (
    id                      UUID PRIMARY KEY,
    entry_type              VARCHAR(32) NOT NULL,
    status                  VARCHAR(32) NOT NULL,
    registration_number     VARCHAR(32) UNIQUE,
    deregistration_type     VARCHAR(32),
    particulars_json        JSONB NOT NULL,
    principal_json           JSONB
);

CREATE INDEX idx_registry_record_status ON registry_record (status);
CREATE INDEX idx_registry_record_registration_number ON registry_record (registration_number);

-- Публичен регистрационен номер (чл. 6, ал. 4 от Наредбата) — монотонна поредица,
-- форматирана в приложението като "РИ-{година}-{6 цифри}" (RegistrationNumber.java).
CREATE SEQUENCE registration_number_seq START WITH 1 INCREMENT BY 1;
