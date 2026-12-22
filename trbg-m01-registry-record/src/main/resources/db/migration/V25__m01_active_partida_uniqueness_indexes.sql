-- M01: самите unique индекси за V23__m01_active_partida_uniqueness.sql — виж коментара
-- там и docs/db-migrations.md, "Отворено" за пълната история. Отделена от V23/старата V24
-- (и двете паднаха на production с вече съществуващи дублиращи се активни партиди);
-- production данните вече са почистени (диагностичните заявки от старата V24 не връщат
-- редове), затова индексите се прилагат тук като нова, чиста миграция.

CREATE UNIQUE INDEX uq_registry_record_active_free
    ON registry_record (declarant_identifier_type, declarant_identifier)
    WHERE principal_json IS NULL
      AND status IN ('SUBMITTED', 'UNDER_REVIEW', 'CORRECTIONS_REQUESTED', 'REGISTERED');

CREATE UNIQUE INDEX uq_registry_record_active_paid_per_principal
    ON registry_record (declarant_identifier_type, declarant_identifier,
                         principal_identifier_type, principal_identifier)
    WHERE principal_json IS NOT NULL
      AND status IN ('SUBMITTED', 'UNDER_REVIEW', 'CORRECTIONS_REQUESTED', 'REGISTERED');
