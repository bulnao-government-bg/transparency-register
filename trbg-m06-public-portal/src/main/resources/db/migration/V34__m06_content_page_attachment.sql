-- M06: прикачени файлове към информационните страници (линкове за сваляне).
-- Администраторът качва PDF/DOCX/XLSX/ODT/ODS през back-office и вмъква
-- Markdown връзка към публичния ендпойнт в тялото на страницата. Нормативно
-- основание: чл. 1, ал. 1 от Наредбата (публичност и информираност).
--
-- Байтовете се пазят в bytea (както issued_certificate.document). Наборът
-- страници е фиксиран (content_page, V31) — затова FK + ON DELETE CASCADE не са
-- задължителни за целостта, но пазят таблицата чиста при бъдещи промени.

CREATE TABLE content_page_attachment (
    id            UUID PRIMARY KEY,
    page_slug     VARCHAR(64) NOT NULL REFERENCES content_page (slug) ON DELETE CASCADE,
    file_name     VARCHAR(255) NOT NULL,
    content_type  VARCHAR(120) NOT NULL,
    byte_size     BIGINT NOT NULL,
    data          BYTEA NOT NULL,
    uploaded_at   TIMESTAMPTZ NOT NULL,
    uploaded_by   VARCHAR(128) NOT NULL
);

CREATE INDEX idx_content_page_attachment_slug ON content_page_attachment (page_slug);
