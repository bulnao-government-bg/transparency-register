-- Печатите на декларациите (с ЕГН на трети лица) да изчезват заедно с партидата (почистване/отхвърляне на чернова).
DELETE FROM declaration_seal s WHERE NOT EXISTS (SELECT 1 FROM registry_record r WHERE r.id = s.registry_record_id);
ALTER TABLE declaration_seal ADD CONSTRAINT fk_declaration_seal_record
    FOREIGN KEY (registry_record_id) REFERENCES registry_record(id) ON DELETE CASCADE;
