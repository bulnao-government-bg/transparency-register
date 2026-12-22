-- M02: самата подписана декларация (PDF), подадена от упълномощено лице
-- (DeclarantCapacity.AUTHORIZED_PERSON) — досега системата валидираше подписа върху
-- декларацията, но не пазеше самите байтове, затова длъжностното лице нямаше как да я
-- прегледа в работния списък (само пълномощното, виж V18). Nullable — SELF/
-- LEGAL_REPRESENTATIVE декларации никога го попълват.

ALTER TABLE declaration ADD COLUMN document BYTEA;
