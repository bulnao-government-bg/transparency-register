-- Тестови сметки за новия eAuth self-signup поток (заявени изрично от
-- потребителя) — вход директно с показаните ЕГН през mock eAuth панела,
-- без нужда от предварителна регистрация. password_hash е случайна
-- заглушка (никога не се проверява при вход, виж AuthController.eauthLogin);
-- пълните имена съвпадат с MockNaturalPersonLookupAdapter, за да изглежда
-- консистентно, ако някой мине и през /eauth/identify с тези ЕГН.

-- Представител на интереси, веднага активна — ЕГН 9005171234.
INSERT INTO user_account (id, username, password_hash, role, person_identifier, full_name, active, created_at,
                           authority_body_code, registration_status)
VALUES ('a0000000-0000-4000-8000-000000000002', '9005171234',
        '$2b$10$2pOBtu7Yt15I.REK3AIfTOnu77qZQESPW151HiGPbfDLPru/bd2Sq',
        'INTEREST_REPRESENTATIVE', '9005171234', 'Иван Тестов Драганов', TRUE, now(), NULL, 'ACTIVE');

-- Администратор на институция по чл. 5, предварително одобрен (за да е веднага
-- ползваем в тестове на CALENDAR_USER CRUD) — ЕГН 8503229879, Министерство на
-- финансите (AREAOFINTEREST код 1000).
INSERT INTO user_account (id, username, password_hash, role, person_identifier, full_name, active, created_at,
                           authority_body_code, registration_status)
VALUES ('a0000000-0000-4000-8000-000000000003', '8503229879',
        '$2b$10$2pOBtu7Yt15I.REK3AIfTOnu77qZQESPW151HiGPbfDLPru/bd2Sq',
        'INSTITUTION_ADMIN', '8503229879', 'Мария Тестова Николова', TRUE, now(), '1000', 'ACTIVE');
