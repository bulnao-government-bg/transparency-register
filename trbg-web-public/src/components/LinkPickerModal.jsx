import { useEffect, useRef, useState } from "react";

/**
 * Модал за свързване на среща(и) с проект(и) на акт — чеклист с търсене, множествен
 * избор, едно потвърждение (matching prototip-obvarzvane-sreshti-aktove.html), вместо
 * предишния еднократен inline избор на един запис наведнъж.
 *
 * {@code candidates}: [{ id, title, subtitle, searchText }] — вече филтрирани от
 * извикващия да изключват вече свързаните записи.
 */
export default function LinkPickerModal({
  open,
  onClose,
  title,
  searchPlaceholder = "Търсене...",
  candidates,
  onConfirm,
  hint,
  confirmLabel = "Свържи и уведоми",
  busy,
  // Допълнително съдържание, рендирано над полето за търсене (напр. "бърза регистрация на нов
  // запис, ако не съществува" — виж MeetingDraftActsSection.jsx) — по избор, останалите
  // извиквания на модала не подават нищо и изгледът остава непроменен.
  extraContent,
  // По-широк вариант (DraftActsPage — модалът показва и вид/идентификатор/наименование на
  // акта над списъка) — по избор, останалите извиквания остават на стандартната ширина.
  wide = false,
}) {
  const [query, setQuery] = useState("");
  const [selected, setSelected] = useState(new Set());
  const closeRef = useRef(null);

  useEffect(() => {
    if (open) {
      setQuery("");
      setSelected(new Set());
    }
  }, [open]);

  // Фокус върху затварящия бутон при отваряне + Escape за затваряне, както Drawer.jsx.
  useEffect(() => {
    if (!open) return;
    closeRef.current?.focus();
    function onKeyDown(e) {
      if (e.key === "Escape") onClose();
    }
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const q = query.trim().toLowerCase();
  const filtered = q ? candidates.filter((c) => c.searchText.toLowerCase().includes(q)) : candidates;

  function toggle(id) {
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className={`modal${wide ? " modal-wide" : ""}`}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="icon-button-link" onClick={onClose} aria-label="Затвори" ref={closeRef}>
            ✕
          </button>
        </div>
        <div className="modal-body">
          {extraContent}
          <div className="search-wrap" style={{ marginBottom: "1rem" }}>
            <span className="ic" aria-hidden="true">🔎</span>
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={searchPlaceholder}
              aria-label={searchPlaceholder.replace(/\.+$/, "")}
            />
          </div>
          {filtered.length === 0 && <p className="muted">Няма намерени записи.</p>}
          {filtered.map((c) => (
            <label key={c.id} className={`pick-row${selected.has(c.id) ? " selected" : ""}`}>
              <input type="checkbox" checked={selected.has(c.id)} onChange={() => toggle(c.id)} />
              <div>
                <div className="t">{c.title}</div>
                <div className="s">{c.subtitle}</div>
              </div>
            </label>
          ))}
        </div>
        <div className="modal-foot">
          <div className="modal-foot-hint" role="status" aria-live="polite">
            {hint(selected.size, [...selected])}
          </div>
          <div className="modal-foot-actions">
            <button type="button" className="link-button" onClick={onClose}>
              Отказ
            </button>
            <button type="button" disabled={selected.size === 0 || busy} onClick={() => onConfirm([...selected])}>
              {confirmLabel}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
