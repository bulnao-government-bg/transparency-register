import { useEffect, useRef } from "react";

/**
 * Стилизирано потвърждение да/не — заменя {@code window.confirm} за действия, които
 * заслужават екранно внимание (одобрение на партида, изтриване на файл, служебно
 * заличаване по равнение). За действия, които искат въведено основание в одитния
 * журнал, ползвай {@link ReasonModal} вместо това.
 */
export default function ConfirmModal({
  open,
  title,
  message,
  confirmLabel = "Потвърди",
  danger = false,
  busy = false,
  onCancel,
  onConfirm,
}) {
  const confirmRef = useRef(null);

  useEffect(() => {
    if (!open) return;
    confirmRef.current?.focus();
    function onKeyDown(e) {
      if (e.key === "Escape") onCancel();
    }
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [open, onCancel]);

  if (!open) return null;

  return (
    <div className="modal-overlay" onClick={onCancel}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title} onClick={(e) => e.stopPropagation()}>
        <div className="modal-head">
          <h2>{title}</h2>
          <button type="button" className="icon-button-link" onClick={onCancel} aria-label="Затвори">
            ✕
          </button>
        </div>
        <div className="modal-body">
          <p>{message}</p>
        </div>
        <div className="modal-foot">
          <div className="modal-foot-actions">
            <button type="button" className="link-button" onClick={onCancel}>
              Отказ
            </button>
            <button
              type="button"
              ref={confirmRef}
              className={danger ? "button-danger" : undefined}
              disabled={busy}
              onClick={onConfirm}
            >
              {confirmLabel}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
