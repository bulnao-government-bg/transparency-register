-- M01: собственик на партидата (account_id) — връзка към trbg-m08-identity.user_account,
-- нужна за self-service "Моите регистрации" / "Промяна на обстоятелства" / добавяне на
-- нови проекти на актове след първоначалната регистрация.
--
-- Nullable и БЕЗ FK constraint towards user_account: модулите М01/М08 остават разделени
-- bounded contexts (hexagonal, ports/adapters) — консистентно с останалата схема, която
-- не ползва cross-module foreign keys. Записи, съществували преди тази промяна, остават
-- без собственик; self-service екраните филтрират само по партиди с попълнен account_id,
-- собственост на текущата сесия.

ALTER TABLE registry_record
    ADD COLUMN account_id UUID;

CREATE INDEX idx_registry_record_account_id ON registry_record (account_id);
