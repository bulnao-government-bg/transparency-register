/**
 * Едно свиваемо табло от accordion-а (прогресивно разгъване, Вариант В от UX/UI одита,
 * docs/UX-UI-audit-2026-08.md, раздел 2.4) — споделено между SelfRegistrationPage.jsx
 * ("Вписване в регистъра") и NewMeetingPage.jsx ("Вписване на среща"), за да имат еднакъв
 * UI/UX. Дефиниран на модулно ниво (не вътре в родителската страница), за да запази стабилна
 * идентичност между рендерите — иначе React би премонтирал DOM-а при всяко въвеждане на
 * символ и полетата вътре биха губили фокус.
 */
export default function AccordionSection({ id, label, sections, openSection, onToggle, isSectionDone, summaryFor, errorSections, children }) {
  const index = sections.findIndex((s) => s.id === id) + 1;
  const open = openSection === id;
  const done = isSectionDone(id);
  const hasError = errorSections?.has(id);
  return (
    <div
      id={id}
      tabIndex={-1}
      className={`reg-acc-item${open ? " open" : ""}${done ? " complete" : ""}${hasError ? " has-error" : ""}`}
    >
      <button type="button" className="reg-acc-head" onClick={() => onToggle(id)} aria-expanded={open}>
        <span className="reg-acc-num" aria-hidden="true">
          {done ? "✓" : index}
        </span>
        <span className="reg-acc-title">{label}</span>
        {hasError && (
          <span className="reg-acc-error-badge" title="Този раздел съдържа невалидни данни" aria-hidden="true">
            !
          </span>
        )}
        {done && !open && <span className="reg-acc-summary">{summaryFor(id)}</span>}
        <svg className="reg-acc-chevron" width="12" height="12" viewBox="0 0 12 12" aria-hidden="true">
          <path
            d="M2.5 4.5L6 8l3.5-3.5"
            stroke="currentColor"
            strokeWidth="1.6"
            fill="none"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </button>
      {open && <div className="reg-acc-body">{children}</div>}
    </div>
  );
}
