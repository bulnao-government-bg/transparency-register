-- M01: GIN индекс за самоличностно съвпадение (ЕГН/ЛНЧ) в "Моите регистрации" — виж
-- docs/superpowers/specs/2026-08-20-identity-based-registry-access-design.md, §2.3.
-- Позволява индексирано @> containment търсене в particulars_json (person/representatives),
-- вместо пълно сканиране на таблицата при всяко зареждане на списъка.

CREATE INDEX idx_registry_record_particulars_json ON registry_record USING gin (particulars_json);
