import { useEffect, useRef } from "react";

/**
 * Центриран модален диалог за детайл на среща/акт (заменя предишния страничен `Drawer`).
 * Същият интерфейс: `open`/`onClose`/`title`/`subtitle`/`children`/`footer`. Ползва общите
 * `.modal*` класове (max-height 88vh, скролваемо тяло). `wide` дава по-широк вариант.
 * Пълните страници (`MeetingDetailPage`/`DraftActDetailPage`) остават за директни линкове.
 */
export default function Modal({ open, onClose, title, subtitle, children, footer, wide = false }) {
  const closeRef = useRef(null);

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

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className={"modal" + (wide ? " modal-wide" : "")}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-head">
          <div>
            <h2>{title}</h2>
            {subtitle && <div className="sub">{subtitle}</div>}
          </div>
          <button type="button" className="icon-button-link" onClick={onClose} aria-label="Затвори" ref={closeRef}>
            ✕
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer && <div className="modal-foot">{footer}</div>}
      </div>
    </div>
  );
}
