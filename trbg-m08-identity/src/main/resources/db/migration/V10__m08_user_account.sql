CREATE TABLE user_account (
    id                UUID PRIMARY KEY,
    username          VARCHAR(128) NOT NULL UNIQUE,
    password_hash     VARCHAR(100) NOT NULL,
    role              VARCHAR(64) NOT NULL,
    person_identifier VARCHAR(64),
    full_name         VARCHAR(255) NOT NULL,
    active            BOOLEAN NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Служебна сметка за първи вход в back-office (част 3 от уеб интерфейса).
-- dev парола: "ChangeMe!2026" (bcrypt) — ЗАДЪЛЖИТЕЛНО се сменя преди
-- каквато и да е употреба извън локална разработка.
INSERT INTO user_account (id, username, password_hash, role, person_identifier, full_name, active, created_at)
VALUES (
    'a0000000-0000-4000-8000-000000000001',
    'admin',
    '$2b$10$2pOBtu7Yt15I.REK3AIfTOnu77qZQESPW151HiGPbfDLPru/bd2Sq',
    'ADMINISTRATOR',
    NULL,
    'Служебен администратор (dev seed)',
    TRUE,
    now()
);
