import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { notifications } from "../api/notifications";

/**
 * Шаблони на е-писмата/съобщенията — само ADMINISTRATOR. Шаблоните се създават с миграции
 * (вървят с кода, който ги праща); тук се редактират само темата и текстът. Позволените
 * полета {{име}} идват от сървъра и се проверяват там при запис.
 */
export default function NotificationTemplatesPage() {
  const [templates, setTemplates] = useState([]);
  const [loading, setLoading] = useState(true);
  const [selected, setSelected] = useState(null);
  const [subjectTemplate, setSubjectTemplate] = useState("");
  const [bodyTemplate, setBodyTemplate] = useState("");
  const [dirty, setDirty] = useState(false);
  const [saveBusy, setSaveBusy] = useState(false);
  const [error, setError] = useState(null);
  const [saveNotice, setSaveNotice] = useState(null);

  useEffect(() => {
    notifications
      .listTemplates()
      .then(setTemplates)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    if (!dirty) return;
    function onBeforeUnload(e) {
      e.preventDefault();
      e.returnValue = "";
    }
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [dirty]);

  function select(template) {
    if (dirty && !window.confirm("Има незаписани промени. Да се изоставят ли?")) return;
    setSelected(template);
    setSubjectTemplate(template.subjectTemplate);
    setBodyTemplate(template.bodyTemplate);
    setDirty(false);
    setError(null);
    setSaveNotice(null);
  }

  async function handleSave(e) {
    e.preventDefault();
    setSaveBusy(true);
    setError(null);
    setSaveNotice(null);
    try {
      const saved = await notifications.updateTemplate(selected.code, { subjectTemplate, bodyTemplate });
      setTemplates((list) => list.map((t) => (t.code === saved.code ? saved : t)));
      setSelected(saved);
      setDirty(false);
      setSaveNotice(`Записано, версия ${saved.version}.`);
    } catch (err) {
      setError(err.message);
    } finally {
      setSaveBusy(false);
    }
  }

  function markDirty(setter) {
    return (e) => {
      setDirty(true);
      setter(e.target.value);
    };
  }

  return (
    <section>
      <h1>Шаблони за съобщения</h1>
      <p className="lead">
        Текстовете на е-писмата и съобщенията във вътрешната кутия. Темата получава автоматично префикс „Регистър за
        прозрачност:“, а е-писмата — стандартен подпис в края; не ги добавяйте в шаблона.
      </p>

      {error && <FormError>{error}</FormError>}
      {saveNotice && (
        <p className="notice" role="status" aria-live="polite">
          {saveNotice}
        </p>
      )}

      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Код</th>
                <th>Кога се изпраща</th>
                <th>Версия</th>
                <th aria-label="Действие" />
              </tr>
            </thead>
            <tbody>
              {templates.length === 0 && (
                <tr>
                  <td colSpan={4}>Няма шаблони.</td>
                </tr>
              )}
              {templates.map((t) => (
                <tr key={t.code} aria-current={selected?.code === t.code ? "true" : undefined}>
                  <td className="mono">{t.code}</td>
                  <td>{t.description || "—"}</td>
                  <td>{t.version}</td>
                  <td>
                    <button type="button" onClick={() => select(t)}>
                      Редактирай
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {selected && (
        <form className="stacked-form card" onSubmit={handleSave}>
          <h2 className="mono">{selected.code}</h2>
          <p>
            Позволени полета:{" "}
            {selected.allowedParams.length === 0
              ? "няма"
              : selected.allowedParams.map((p) => (
                  <code key={p} style={{ marginRight: "0.5rem" }}>
                    {`{{${p}}}`}
                  </code>
                ))}
          </p>
          <label>
            Тема (един ред)
            <input value={subjectTemplate} onChange={markDirty(setSubjectTemplate)} required />
          </label>
          <label>
            Текст
            <textarea rows={8} value={bodyTemplate} onChange={markDirty(setBodyTemplate)} required />
          </label>
          <div className="row-actions">
            <button type="submit" disabled={saveBusy || !dirty}>
              {saveBusy ? "Записване…" : "Запиши шаблона"}
            </button>
            <button type="button" onClick={() => select(selected)} disabled={saveBusy || !dirty}>
              Откажи промените
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
