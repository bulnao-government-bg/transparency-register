-- M02: заявление за заличаване на вписването по чл. 16, ал. 1 ЗППИ / чл. 8, ал. 1 от Наредбата
-- (docs/deregistration.md). Статусът е на ЗАЯВЛЕНИЕТО; партидата остава REGISTERED до заличаването.

CREATE TABLE deregistration_request (
    id                 UUID PRIMARY KEY,
    registry_record_id UUID NOT NULL REFERENCES registry_record (id) ON DELETE CASCADE,
    status             VARCHAR(32) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    status_since       TIMESTAMPTZ NOT NULL,
    capacity           VARCHAR(32),
    review_note        TEXT,
    instructions       TEXT,
    escalated_at       TIMESTAMPTZ
);

CREATE INDEX idx_deregistration_request_record ON deregistration_request (registry_record_id, created_at);

-- Най-много едно незавършено заявление по партида (П1) — реалната защита при конкурентно започване.
CREATE UNIQUE INDEX uq_deregistration_request_open ON deregistration_request (registry_record_id)
    WHERE status IN ('DRAFT', 'UNDER_REVIEW', 'CORRECTIONS_REQUESTED');

-- Печати (SEAL — по един на подписващ), подписани декларации, пълномощно, приложения.
CREATE TABLE deregistration_document (
    id                UUID PRIMARY KEY,
    request_id        UUID NOT NULL REFERENCES deregistration_request (id) ON DELETE CASCADE,
    kind              VARCHAR(32) NOT NULL,
    signer_identifier VARCHAR(32),
    label             VARCHAR(256),
    sha256            VARCHAR(64),
    content           BYTEA NOT NULL,
    signature_valid   BOOLEAN,
    failure_reason    TEXT,
    created_at        TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_deregistration_document_request ON deregistration_document (request_id, kind);
CREATE UNIQUE INDEX uq_deregistration_document_seal ON deregistration_document (request_id, signer_identifier)
    WHERE kind = 'SEAL';
