-- M12: индекс за междуагрегатните справки на М13 (отчетност/статистика),
-- добавени с ReadJournal.findByEventTypesAndOccurredAtBetween.
-- Нормативно основание за самата справка: чл. 19, ал. 2 ЗППИ (годишен доклад).

CREATE INDEX idx_journal_entry_event_type_occurred_at ON journal_entry (event_type, occurred_at);
