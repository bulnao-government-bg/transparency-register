-- Партньорски API клиент (OAuth2 client-credentials) за орган/лице по чл. 5.
-- Точно ЕДИН на институция (authority_body_code UNIQUE). Създава/ротира/
-- деактивира го одобрен INSTITUTION_ADMIN за собствената си институция;
-- системният ADMINISTRATOR има надзорен изглед над всички.
-- Виж docs/adr/ADR-0003-auth-planes.md и docs/partner-api.md.
CREATE TABLE partner_api_client (
    id                    UUID PRIMARY KEY,
    client_id             VARCHAR(64)  NOT NULL UNIQUE,
    -- bcrypt hash на client_secret — самата тайна се показва веднъж при създаване/ротация
    secret_hash           VARCHAR(100) NOT NULL,
    authority_body_code   VARCHAR(64)  NOT NULL UNIQUE,
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- ЕГН/username на INSTITUTION_ADMIN-а, който е създал клиента (за журнала/одита)
    created_by            VARCHAR(64)  NOT NULL,
    secret_rotated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_partner_api_client_authority_body_code ON partner_api_client (authority_body_code);
