import { useEffect } from "react";

/** Кратко потвърждение долу вдясно (напр. брой уведомени представители на интереси при
 * свързване по чл. 11, ал. 2) — автоматично изчезва. Едно наведнъж, не купчина. */
export default function Toast({ toast, onDismiss }) {
  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(onDismiss, 3800);
    return () => clearTimeout(timer);
  }, [toast, onDismiss]);

  if (!toast) return null;

  return (
    <div className="toast-wrap" role="status" aria-live="polite">
      <div className={`toast${toast.ok ? " ok" : ""}`}>
        <span aria-hidden="true">{toast.ok ? "✅" : "ℹ️"}</span> {toast.message}
      </div>
    </div>
  );
}
