-- M05: заменя двете отделни незадължителни полета (national_assembly_signature/
-- pok_consultation_number) с act_type (ACTTYPE номенклатура, М11) + identifier — огледално на
-- модела вече ползван от М01/М04 за декларации/срещи. Добавя institutional scoping
-- (registered_by_authority_body_code) и глобален composite unique constraint
-- (act_type, identifier, publication_url) — реален публикуван акт не бива да се дублира в
-- регистъра, независимо коя институция/потребител го въвежда.

ALTER TABLE draft_act ADD COLUMN act_type VARCHAR(32);
ALTER TABLE draft_act ADD COLUMN identifier VARCHAR(64);
ALTER TABLE draft_act ADD COLUMN registered_by_authority_body_code VARCHAR(32);

UPDATE draft_act SET
    act_type = CASE
        WHEN national_assembly_signature IS NOT NULL THEN 'SIGNNA'
        WHEN pok_consultation_number IS NOT NULL THEN 'NUMOK'
        ELSE 'OTHER'
    END,
    identifier = COALESCE(national_assembly_signature, pok_consultation_number);

ALTER TABLE draft_act ALTER COLUMN act_type SET NOT NULL;
-- registered_by_authority_body_code остава NULL-able за редове отпреди тази промяна — собственикът
-- им не е бил записван никъде, не се измисля.

ALTER TABLE draft_act DROP CONSTRAINT chk_draft_act_has_identifier;
DROP INDEX idx_draft_act_ns_signature;
DROP INDEX idx_draft_act_pok_number;
ALTER TABLE draft_act DROP COLUMN national_assembly_signature;
ALTER TABLE draft_act DROP COLUMN pok_consultation_number;

CREATE UNIQUE INDEX ux_draft_act_type_identifier_url ON draft_act (act_type, identifier, publication_url);
CREATE INDEX idx_draft_act_authority_body_code ON draft_act (registered_by_authority_body_code);
