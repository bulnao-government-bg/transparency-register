-- Пускания на равнението с първичните регистри (преглед -> избор -> прилагане -> отчет).
CREATE TABLE reconciliation_run (
    id           UUID PRIMARY KEY,
    kind         VARCHAR(16)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    started_by   VARCHAR(128) NOT NULL,
    started_at   TIMESTAMPTZ  NOT NULL,
    finished_at  TIMESTAMPTZ,
    total        INT          NOT NULL DEFAULT 0,
    processed    INT          NOT NULL DEFAULT 0,
    applied_by   VARCHAR(128),
    applied_at   TIMESTAMPTZ
);

-- Най-много едно пускане в статус RUNNING едновременно.
CREATE UNIQUE INDEX ux_reconciliation_run_running ON reconciliation_run ((1)) WHERE status = 'RUNNING';

CREATE TABLE reconciliation_item (
    id                       UUID PRIMARY KEY,
    run_id                   UUID         NOT NULL REFERENCES reconciliation_run(id) ON DELETE CASCADE,
    registry_record_id       UUID         NOT NULL,
    subject_name             VARCHAR(512) NOT NULL,
    record_modified_at       TIMESTAMPTZ,
    deregistration_reason    VARCHAR(512),
    proposed_representatives JSONB,
    changes                  JSONB        NOT NULL,
    notes                    JSONB        NOT NULL,
    decision                 VARCHAR(16)  NOT NULL,
    decision_note            VARCHAR(512)
);

CREATE INDEX ix_reconciliation_item_run ON reconciliation_item (run_id);
