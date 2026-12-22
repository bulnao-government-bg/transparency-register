-- Мотиви за отказ на заявка (INSTITUTION_ADMIN и др.) — задължителни при отказ,
-- виждат се в одитния журнал и в известието до заявителя.
ALTER TABLE user_account ADD COLUMN rejection_reason TEXT;
