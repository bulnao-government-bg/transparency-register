import { useState } from "react";

/**
 * Частично маскирано ЕГН/ЛНЧ в администраторски таблици ("750101••••") с бутон за пълно
 * разкриване при нужда — вместо чист текст (UX преглед, т. 11 / принцип за минимизация на
 * данните). Разкриването е само локално UI състояние, не отделна заявка.
 */
export default function MaskedIdentifier({ value }) {
  const [revealed, setRevealed] = useState(false);
  if (!value) return <span className="muted">—</span>;
  const masked = value.length > 6 ? `${value.slice(0, 6)}••••` : value;
  return (
    <span className="masked-identifier">
      <span className="mono">{revealed ? value : masked}</span>
      <button
        type="button"
        className="reveal-button"
        aria-pressed={revealed}
        onClick={() => setRevealed((r) => !r)}
      >
        {revealed ? "скрий" : "покажи"}
      </button>
    </span>
  );
}
