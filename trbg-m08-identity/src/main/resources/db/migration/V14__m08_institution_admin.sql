-- Институционален администратор (Actor.Role.INSTITUTION_ADMIN) — одобрява се
-- от системния ADMINISTRATOR (виж UserAdminController, back-office-only).
-- authority_body_code скоупва бъдещото управление на потребители (Фаза 2)
-- само за собствената институция по чл. 5 (по модел на m04.Meeting.authorityBodyCode).
ALTER TABLE user_account
    ADD COLUMN authority_body_code VARCHAR(64),
    ADD COLUMN registration_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE';

CREATE INDEX idx_user_account_authority_body_code ON user_account (authority_body_code);
CREATE INDEX idx_user_account_registration_status ON user_account (registration_status);
