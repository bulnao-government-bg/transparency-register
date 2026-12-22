-- M08: премахва user_account.password_hash. Входът е само през eAuth (външни роли) и КЕП
-- (back-office). Колоната пазеше случайна, никога не проверявана стойност, останала от модела
-- с потребителско име и парола. username остава: той е ключът за вход и subject в JWT.
ALTER TABLE user_account DROP COLUMN password_hash;
