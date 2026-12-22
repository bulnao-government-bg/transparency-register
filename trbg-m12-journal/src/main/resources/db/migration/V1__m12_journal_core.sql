-- M12: Журнал, одит и удостоверяване на време
-- Нормативно основание: чл. 12, ал. 1-9 НОИИСРЕАУ; чл. 52б, ал. 1, т. 6 ЗЕУ.
--
-- Журналът е append-only: записите не се променят и не се изтриват след създаване.
-- Целостта се гарантира с BEFORE UPDATE/DELETE тригер (не с GRANT/REVOKE, защото
-- собственикът на таблицата на практика винаги може да заобиколи REVOKE) и с
-- криптографска SHA-256 хеш-верига на ниво приложение (виж HashChain.java).

CREATE TABLE journal_entry (
    id                  UUID PRIMARY KEY,
    sequence_no         BIGINT GENERATED ALWAYS AS IDENTITY,
    aggregate_id        UUID NOT NULL,
    event_type          VARCHAR(128) NOT NULL,
    payload_json        JSONB NOT NULL,
    actor_type          VARCHAR(16) NOT NULL CHECK (actor_type IN ('PERSON', 'SYSTEM')),
    actor_identifier    VARCHAR(256) NOT NULL,
    actor_role          VARCHAR(64),
    occurred_at         TIMESTAMPTZ NOT NULL,
    timestamp_at        TIMESTAMPTZ NOT NULL,
    timestamp_issuer    VARCHAR(256) NOT NULL,
    timestamp_token     BYTEA,
    previous_hash       VARCHAR(64),
    hash                VARCHAR(64) NOT NULL
);

CREATE INDEX idx_journal_entry_aggregate ON journal_entry (aggregate_id, sequence_no);

-- Забрана за промяна/изтриване на веднъж записан журнален запис.
CREATE OR REPLACE FUNCTION fn_journal_entry_forbid_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'journal_entry е append-only (чл. 12, ал. 1 НОИИСРЕАУ) - % не е позволено (id=%)',
        TG_OP, COALESCE(OLD.id, NULL);
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_journal_entry_immutable
    BEFORE UPDATE OR DELETE ON journal_entry
    FOR EACH ROW EXECUTE FUNCTION fn_journal_entry_forbid_mutation();
