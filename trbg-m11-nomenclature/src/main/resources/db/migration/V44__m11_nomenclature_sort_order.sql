-- Ред на показване в падащите менюта и в администраторския списък — витринна
-- метаданна, независима от периода на валидност/версионирането на стойността.
ALTER TABLE nomenclature_value ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
