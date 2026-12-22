-- M06: Публичен портал и справки — издадени удостоверения
-- Нормативно основание: чл. 1, ал. 1, т. 1 от Наредбата; чл. 52б, ал. 1, т. 4 ЗЕУ.
--
-- issued_certificate пази снимка на публичните обстоятелства към момента на
-- издаване (snapshot_json), независима от по-късни промени в партидата —
-- проверката по verification_code трябва да работи и след промяна/заличаване.

CREATE TABLE issued_certificate (
    verification_code   UUID PRIMARY KEY,
    issued_at            TIMESTAMPTZ NOT NULL,
    snapshot_json        JSONB NOT NULL
);
