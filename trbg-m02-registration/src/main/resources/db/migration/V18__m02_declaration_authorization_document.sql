-- M02: пълномощно (PDF) за декларации, подадени от упълномощено лице
-- (DeclarantCapacity.AUTHORIZED_PERSON) — досега системата изискваше само подписаната
-- декларация, без механизъм за прикачане на самото овластяващо пълномощно. Nullable —
-- SELF/LEGAL_REPRESENTATIVE декларации никога го попълват.

ALTER TABLE declaration ADD COLUMN authorization_document BYTEA;
