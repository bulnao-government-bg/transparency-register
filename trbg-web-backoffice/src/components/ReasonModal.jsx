import { useEffect, useRef, useState } from "react";
import FormError from "./FormError";

/**
 * Модал с преглед преди потвърждение за официален текст, който се изпраща/записва в
 * одитния журнал (указания за нередовности, основание за служебно заличаване) —
 * заменя предишния {@code window.prompt}, който е еднолинеен, не позволява преглед на
 * въведения текст преди подаване и се губи изцяло при случаен Cancel/Escape.
 */
export default function ReasonModal({ open, title, label, placeholder, confirmLabel = "Потвърди", onCancel, onConfirm, busy, error }) {
  const [value, setValue] = useState("");
  const textareaRef = useRef(null);

  useEffect(() => {
    if (open) setValue("");
  }, [open]);

  useEffect(() => {
    if (!open) return;
    textareaRef.current?.focus();
    function onKeyDown(e) {
      if (e.key === "Escape") onCancel();
    }
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [open, onCancel]);

  if (!open) return null;

  function handleSubmit(e) {
    e.preventDefault();
    const trimmed = value.trim();
    if (!trimmed) return;
    onConfirm(trimmed);
  }

  return (
    <div className="modal-overlay" onClick={onCancel}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title} onClick={(e) => e.stopPropagation()}>
        <form onSubmit={handleSubmit}>
          <div className="modal-head">
            <h2>{title}</h2>
            <button type="button" className="icon-button-link" onClick={onCancel} aria-label="Затвори">
              ✕
            </button>
          </div>
          <div className="modal-body">
            <label className="reason-modal-label">
              {label}
              <textarea
                ref={textareaRef}
                value={value}
                onChange={(e) => setValue(e.target.value)}
                rows={4}
                placeholder={placeholder}
                required
              />
            </label>
            {error && <FormError>{error}</FormError>}
          </div>
          <div className="modal-foot">
            <div className="modal-foot-hint">Прегледайте текста — действието се записва в одитния журнал.</div>
            <div className="modal-foot-actions">
              <button type="button" className="link-button" onClick={onCancel}>
                Отказ
              </button>
              <button type="submit" disabled={busy || !value.trim()}>
                {confirmLabel}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
}
