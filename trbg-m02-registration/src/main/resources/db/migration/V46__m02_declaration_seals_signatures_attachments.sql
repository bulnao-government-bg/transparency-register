-- Декларация за всеки законен представител: запечатан документ по подписващ,
-- подписи по подписващ и допълнителни документи към подаването.
CREATE TABLE declaration_seal (
    registry_record_id  UUID         NOT NULL,
    signer_identifier   VARCHAR(32)  NOT NULL,
    hash                VARCHAR(64)  NOT NULL,
    document            BYTEA        NOT NULL,
    sealed_at           TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (registry_record_id, signer_identifier)
);

CREATE TABLE declaration_signature (
    id                  UUID PRIMARY KEY,
    declaration_id      UUID         NOT NULL REFERENCES declaration(id),
    signer_identifier   VARCHAR(32)  NOT NULL,
    signer_full_name    VARCHAR(256) NOT NULL,
    signature_valid     BOOLEAN      NOT NULL,
    signer_identity     VARCHAR(256),
    failure_reason      VARCHAR(512),
    document            BYTEA        NOT NULL
);
CREATE INDEX idx_declaration_signature_declaration ON declaration_signature (declaration_id);

CREATE TABLE declaration_attachment (
    id              UUID PRIMARY KEY,
    declaration_id  UUID         NOT NULL REFERENCES declaration(id),
    description     VARCHAR(256),
    document        BYTEA        NOT NULL
);
CREATE INDEX idx_declaration_attachment_declaration ON declaration_attachment (declaration_id);
