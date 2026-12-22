-- Дедупликация на партньорските POST заявки (Idempotency-Key). Повторна заявка
-- със същия ключ от същия клиент връща оригиналния отговор; същият ключ с друго
-- тяло -> 409. Пази се и операторската референция (per-request одит на партньора,
-- Q11 от ADR-0003). Записите се чистят периодично (> 48ч) — виж PartnerIdempotency.
CREATE TABLE partner_request (
    id                  UUID PRIMARY KEY,
    client_id           VARCHAR(64)  NOT NULL,
    idempotency_key     VARCHAR(200) NOT NULL,
    request_hash        VARCHAR(64)  NOT NULL,
    response_status     INTEGER      NOT NULL,
    response_body       TEXT         NOT NULL,
    operator_reference  VARCHAR(128),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_partner_request_key UNIQUE (client_id, idempotency_key)
);

CREATE INDEX idx_partner_request_created_at ON partner_request (created_at);
