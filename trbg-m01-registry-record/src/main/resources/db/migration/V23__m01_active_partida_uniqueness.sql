-- M01: unique constraint за активни партиди по ФЛ/ЮЛ и възмездност — колони +
-- backfill само (самите unique индекси са отделно в
-- V24__m01_active_partida_uniqueness_indexes.sql).
--
-- Едно лице/дружество може да има най-много ЕДНА активна безвъзмездна партида,
-- и най-много ЕДНА активна възмездна партида на възложител (много възмездни
-- партиди са позволени, но всяка към РАЗЛИЧЕН възложител — за нов проект към
-- вече регистриран възложител се ползва "Добави проекти на актове", не нова
-- партида). "Активна" = статус SUBMITTED/UNDER_REVIEW/CORRECTIONS_REQUESTED/
-- REGISTERED (не DRAFT, не терминалните SUBMISSION_DATA_DELETED/DEREGISTERED).
--
-- particulars_json/principal_json са JSONB с два различни разчита (ФЛ/ЮЛ) —
-- денормализираме самоличността в plain колони (огледално на вече съществуващия
-- principal_type дискриминатор), вместо expression индекс върху JSON пътища,
-- за да не се чупи тихо при промяна на JSON формата. identifier_type колоните
-- пазят празен низ (НЕ NULL) за ЮЛ/ЮЛ-възложител — Postgres третира два NULL-a
-- като различни в UNIQUE индекс, затова празен низ е единственият начин два ЮЛ
-- записа реално да се сблъскат.
--
-- ВАЖНО: първоначалната версия на тази миграция включваше и двата UNIQUE
-- индекса директно тук — паднаха на реалния деплоймънт, защото вече имаше
-- истински дублиращи се активни партиди в базата (напр. ЕГН 1111111110 с 2+
-- активни безвъзмездни партиди). Индексите са преместени в отделна миграция
-- (V24), която трябва да се приложи РЪЧНО, след като дублиращите се партиди
-- бъдат разрешени през нормалния служебен път (заличаване по чл. 8 от
-- Наредбата на излишните), не автоматично от миграция — кое от дублиращите се
-- вписвания е "истинското" е бизнес/правна преценка, не техническо решение.

ALTER TABLE registry_record
    ADD COLUMN declarant_identifier_type VARCHAR(32) NOT NULL DEFAULT '',
    ADD COLUMN declarant_identifier      VARCHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN principal_identifier_type VARCHAR(32),
    ADD COLUMN principal_identifier      VARCHAR(64);

-- Обратна съвместимост за евентуални вече съществуващи редове (в тази версия на
-- проекта registry_record няма seed данни, но миграцията остава коректна и при
-- реални вече вписани партиди) — извлича самоличността от particulars_json/
-- principal_json по същите пътища, по които Jackson ги сериализира.
UPDATE registry_record
SET declarant_identifier_type = CASE WHEN entry_type = 'NATURAL_PERSON'
        THEN particulars_json -> 'person' ->> 'identifierType' ELSE '' END,
    declarant_identifier = CASE WHEN entry_type = 'NATURAL_PERSON'
        THEN particulars_json -> 'person' ->> 'identifier'
        ELSE particulars_json -> 'identity' ->> 'identifier' END;

UPDATE registry_record
SET principal_identifier_type = CASE WHEN principal_type = 'NP'
        THEN principal_json -> 'person' ->> 'identifierType' ELSE '' END,
    principal_identifier = CASE WHEN principal_type = 'NP'
        THEN principal_json -> 'person' ->> 'identifier'
        ELSE principal_json -> 'identity' ->> 'identifier' END
WHERE principal_json IS NOT NULL;
