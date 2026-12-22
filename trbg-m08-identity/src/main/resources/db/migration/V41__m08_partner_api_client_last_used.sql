-- Проследяване кога партньорският API клиент последно е получил токен (приближение
-- на "последно използван" — виж коментара в PartnerApiClientService#authenticate).
ALTER TABLE partner_api_client ADD COLUMN last_used_at TIMESTAMPTZ NULL;
