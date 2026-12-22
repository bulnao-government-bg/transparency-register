-- M01: самият подпечатан PDF на декларацията (не само хешът му) — за да не се
-- генерира (и подписва наново с печата) при всяко сваляне, а само веднъж.

ALTER TABLE registry_record
    ADD COLUMN sealed_declaration_document BYTEA;
