-- M11: Номенклатури и информационни обекти
-- Нормативно основание: чл. 5, ал. 4 от Наредбата; чл. 11, ал. 6 НОИИСРЕАУ.
--
-- Забележка за версионирането на V-номерата на миграциите между модулите:
-- всеки модул носи собствените си Flyway скриптове в classpath:db/migration,
-- а Spring Boot ги обединява в едно плоско пространство при разгръщане на trbg-app.
-- Номерата затова се разпределят на диапазони по модул, вижте docs/db-migrations.md.

CREATE TABLE nomenclature_value (
    id              UUID PRIMARY KEY,
    type            VARCHAR(64) NOT NULL,
    code            VARCHAR(64) NOT NULL,
    name            VARCHAR(512) NOT NULL,
    valid_from      DATE NOT NULL,
    valid_until     DATE,
    UNIQUE (type, code, valid_from)
);

CREATE INDEX idx_nomenclature_value_type ON nomenclature_value (type);

-- Начални стойности (примерни, за разработка) — пълните списъци се потвърждават
-- в техническото задание и/или се синхронизират автоматично през М09 (ПОК номенклатура).
-- Забележка: "name" съдържа официалните български наименования (легитимно съдържание
-- на данните, не транслитерация на идентификатори).
INSERT INTO nomenclature_value (id, type, code, name, valid_from) VALUES
    (gen_random_uuid(), 'LEGAL_FORM', 'ET',                'Едноличен търговец', DATE '2026-01-01'),
    (gen_random_uuid(), 'LEGAL_FORM', 'OOD',               'Дружество с ограничена отговорност', DATE '2026-01-01'),
    (gen_random_uuid(), 'LEGAL_FORM', 'EOOD',              'Еднолично дружество с ограничена отговорност', DATE '2026-01-01'),
    (gen_random_uuid(), 'LEGAL_FORM', 'AD',                'Акционерно дружество', DATE '2026-01-01'),
    (gen_random_uuid(), 'LEGAL_FORM', 'SDRUZHENIE',        'Сдружение с нестопанска цел', DATE '2026-01-01'),
    (gen_random_uuid(), 'LEGAL_FORM', 'FONDATSIA',         'Фондация', DATE '2026-01-01'),
    (gen_random_uuid(), 'COUNTRY',    'BG',                'България', DATE '2026-01-01'),
    (gen_random_uuid(), 'ORGANIZATION_TYPE', 'TRADE_COMPANY',    'Търговско дружество', DATE '2026-01-01'),
    (gen_random_uuid(), 'ORGANIZATION_TYPE', 'NON_PROFIT_ENTITY','Юридическо лице с нестопанска цел', DATE '2026-01-01');
