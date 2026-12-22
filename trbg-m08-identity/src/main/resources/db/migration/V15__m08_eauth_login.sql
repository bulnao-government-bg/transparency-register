-- Вход вече е само eAuth (ЕГН/ЛНЧ), не username/парола (виж AuthController) —
-- person_identifier става фактическия login ключ. UNIQUE е partial индекс
-- (не table-level constraint), защото реалният деплоймънт вече има редове
-- със стойност '' (празен низ, не NULL — старото поле "ЕГН/ЛНЧ (по избор)"
-- беше празно, не липсващо) — table-level UNIQUE ги брои за дубликат
-- (Postgres допуска произволен брой NULL, но НЕ произволен брой еднакви
-- '' стойности) и събаря миграцията. Partial индексът изключва NULL/''
-- изцяло от проверката за уникалност, важи само за реални ЕГН/ЛНЧ.
-- authorization_order_document пази PDF заповедта за упълномощаване,
-- приложена от заявител за INSTITUTION_ADMIN — одобряващият Администратор
-- трябва реално да я прегледа преди решение (виж UserAccount javadoc).
ALTER TABLE user_account
    ADD COLUMN authorization_order_document BYTEA;

CREATE UNIQUE INDEX uq_user_account_person_identifier ON user_account (person_identifier)
    WHERE person_identifier IS NOT NULL AND person_identifier <> '';

-- Backfill на dev seed админа от V10 — иначе става недостижим след смяната
-- на входа от username/парола на ЕГН/ЛНЧ.
UPDATE user_account SET person_identifier = '7501011232' WHERE username = 'admin';
