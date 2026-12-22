-- M01: дати на вписване/заличаване и причина за заличаване като колони на партидата
-- (досега — само в журнала М12). Основа за: проверката на номера на РИ при срещи (М04 —
-- партидата трябва да е вписана към датата на срещата), 6-месечната проверка при заличаване
-- по заявление (чл. 16, ал. 1 ЗППИ), публичната дата на заличаване и 5-годишния срок
-- (чл. 16, ал. 2 ЗППИ). Виж docs/deregistration.md.

ALTER TABLE registry_record
    ADD COLUMN registered_at         TIMESTAMPTZ,
    ADD COLUMN deregistered_at       TIMESTAMPTZ,
    ADD COLUMN deregistration_reason TEXT;

-- Попълване за вече вписаните/заличените партиди от журнала (единственият източник досега).
UPDATE registry_record r
SET registered_at = (SELECT MIN(j.occurred_at) FROM journal_entry j
                     WHERE j.aggregate_id = r.id AND j.event_type = 'RegistryRecordRegistered')
WHERE r.registration_number IS NOT NULL;

UPDATE registry_record r
SET deregistered_at       = d.occurred_at,
    deregistration_reason = d.reason
FROM (SELECT DISTINCT ON (j.aggregate_id) j.aggregate_id, j.occurred_at,
             j.payload_json::jsonb ->> 'reason' AS reason
      FROM journal_entry j
      WHERE j.event_type = 'RegistryRecordDeregistered'
      ORDER BY j.aggregate_id, j.sequence_no DESC) d
WHERE r.id = d.aggregate_id AND r.status = 'DEREGISTERED';
