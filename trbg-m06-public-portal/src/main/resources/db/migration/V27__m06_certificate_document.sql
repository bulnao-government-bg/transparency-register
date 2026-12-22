-- M06: удостоверението вече носи генерирания PDF (Приложение А дизайн) + партидата, за която
-- е издадено — за да може self-service изтеглянето да намери последното удостоверение на
-- дадена партида и да прецени дали данните са се променили оттогава (виж
-- CertificateService#issueForDownload), вместо да издава ново удостоверение (нов
-- verification_code) на всяко сваляне.

ALTER TABLE issued_certificate
    ADD COLUMN registry_record_id UUID,
    ADD COLUMN document           BYTEA;

CREATE INDEX idx_issued_certificate_registry_record_id ON issued_certificate (registry_record_id);
