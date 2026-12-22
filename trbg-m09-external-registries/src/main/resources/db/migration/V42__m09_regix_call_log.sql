-- М09: технически лог на RegiX SOAP извикванията (диагностика/наблюдение).
-- НЕ е правният одитен журнал по чл. 12, ал. 2 ЗППИ (виж journal_entry, М12) —
-- този тук е обикновена, не hash-верижна таблица; служи за отстраняване на
-- проблеми (кой оператор, колко е отнело, какъв е бил изходът).
CREATE TABLE regix_call_log (
    id BIGSERIAL PRIMARY KEY,
    operation VARCHAR(255) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    duration_ms BIGINT NOT NULL,
    http_status INTEGER,
    outcome VARCHAR(32) NOT NULL,
    error_message TEXT,
    service_uri VARCHAR(255),
    masked_identifier VARCHAR(16),
    -- само когато trbg.regix.log-raw-xml=true (по подразбиране изключено — носи лични данни)
    raw_request TEXT,
    raw_response TEXT
);

CREATE INDEX idx_regix_call_log_started_at ON regix_call_log (started_at);
CREATE INDEX idx_regix_call_log_outcome ON regix_call_log (outcome);
