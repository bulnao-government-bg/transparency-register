-- M01: хеш на подпечатания PDF на декларацията (SHA-256, hex) — виж
-- docs/superpowers/specs/2026-08-21-declaration-signing-verification-design.md.
-- Записва се при генериране на декларацията за подписване (сваляне), сравнява се при
-- качване на подписаната декларация, за да се докаже че подписаното Е точно нашата
-- генерирана декларация, не друг файл.

ALTER TABLE registry_record
    ADD COLUMN sealed_declaration_hash VARCHAR(64);
