-- M01: разширение на регистровата партида по спецификацията на вписването
-- ("Lobbyist" обект, ekranRegistyr.xlsx) — многозначни сфери на дейност
-- (policyAreas) и области на интерес (areaOfInterest), декларирани проекти
-- на актове (draftActs), и типизиран възложител (principal_type/-json,
-- заменя предходния структуриран Principal с period_from/period_to, никога
-- материализиран в схемата — виж trbg-m01-registry-record/src/main/java/.../Principal.java).
--
-- DEFAULT '[]'::jsonb е само за структурна съвместимост при ALTER на
-- съществуваща (dev/празна) таблица — самият домейн (RegistryRecord) отказва
-- празни списъци при зареждане (spec: policyAreas/areaOfInterest/draftActs
-- са cardinality 1..*), затова НЕ се разчита на default-а за реални записи.

ALTER TABLE registry_record
    ADD COLUMN principal_type       VARCHAR(8),
    ADD COLUMN policy_areas_json    JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN area_of_interest_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN draft_acts_json      JSONB NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE registry_record ALTER COLUMN policy_areas_json DROP DEFAULT;
ALTER TABLE registry_record ALTER COLUMN area_of_interest_json DROP DEFAULT;
ALTER TABLE registry_record ALTER COLUMN draft_acts_json DROP DEFAULT;
