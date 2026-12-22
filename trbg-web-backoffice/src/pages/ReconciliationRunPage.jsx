import { useCallback, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import FormError from "../components/FormError";
import ConfirmModal from "../components/ConfirmModal";
import { reconciliation, RUN_KIND_LABELS, RUN_STATUS_LABELS } from "../api/reconciliation";

const DECISION_LABELS = {
  PENDING: "Чака",
  APPLIED: "Приложено",
  POSTPONED: "Отложено",
  SKIPPED_STALE: "Пропуснато",
  FAILED: "Неуспешно",
};

const CHANGE_LABELS = { ADDED: "Добавен", REMOVED: "Премахнат", RENAMED: "Преименуван", BIRTH_DATE_CHANGED: "Променен" };

function maskId(id) {
  return id.length > 6 ? id.slice(0, 6) + "••••" : id;
}

function describeChange(c) {
  // За OTHER (чужденец без ЕГН/ЛНЧ) идентификаторът е датата на раждане.
  const ident =
    c.identifierType === "OTHER"
      ? c.identifier
        ? `дата на раждане ${c.identifier}`
        : "без дата на раждане"
      : maskId(c.identifier || "");
  if (c.kind === "BIRTH_DATE_CHANGED") {
    return `${c.fullName}: нова дата на раждане ${c.identifier || "—"}`;
  }
  const name = c.kind === "RENAMED" ? `${c.previousFullName} → ${c.fullName}` : c.fullName;
  return `${CHANGE_LABELS[c.kind] || c.kind}: ${name} (${ident})`;
}

export default function ReconciliationRunPage() {
  const { id } = useParams();
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [selected, setSelected] = useState(null); // Set<recordId>; по подразбиране всички actionable
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    return reconciliation
      .get(id)
      .then((d) => {
        setData(d);
        // Селекцията се задава само при PREVIEW_READY — докато тече, редовете още не са пълни.
        if (d.run.status === "PREVIEW_READY") {
          setSelected((prev) => prev ?? new Set(d.items.filter((i) => i.actionable).map((i) => i.recordId)));
        }
      })
      .catch((err) => setError(err.message));
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  const running = data?.run.status === "RUNNING";
  useEffect(() => {
    if (!running) return undefined;
    const timer = setInterval(load, 3000);
    return () => clearInterval(timer);
  }, [running, load]);

  function toggle(recordId) {
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(recordId)) next.delete(recordId);
      else next.add(recordId);
      return next;
    });
  }

  async function apply() {
    setBusy(true);
    setError(null);
    try {
      await reconciliation.apply(id, [...(selected ?? [])]);
      setConfirmOpen(false);
      await load();
    } catch (err) {
      setConfirmOpen(false);
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (!data) {
    return <section>{error ? <FormError>{error}</FormError> : <p>Зареждане…</p>}</section>;
  }

  const { run, items } = data;
  const preview = run.status === "PREVIEW_READY";
  const readOnly = run.status === "APPLIED" || run.status === "SUPERSEDED" || run.status === "FAILED";

  return (
    <section>
      <p>
        <Link to="/reconciliation">← Равнение с външни регистри</Link>
      </p>
      <h1>Равнение — {RUN_KIND_LABELS[run.kind] || run.kind}</h1>
      <p>
        Статус: {RUN_STATUS_LABELS[run.status] || run.status}
        {running && `… ${run.processed} от ${run.total}`}
      </p>
      {error && <FormError>{error}</FormError>}

      {(preview || readOnly) && (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                {preview && <th>Избор</th>}
                <th>Партида</th>
                <th>Промени</th>
                <th>Информация</th>
                {readOnly && <th>Решение</th>}
              </tr>
            </thead>
            <tbody>
              {items.length === 0 && (
                <tr>
                  <td colSpan={5}>Няма разлики.</td>
                </tr>
              )}
              {items.map((i) => (
                <tr key={i.recordId}>
                  {preview && (
                    <td>
                      {i.actionable && (
                        <input
                          type="checkbox"
                          aria-label={`Избери ${i.subjectName}`}
                          checked={selected?.has(i.recordId) ?? false}
                          onChange={() => toggle(i.recordId)}
                        />
                      )}
                    </td>
                  )}
                  <td>
                    <Link to={`/registry-records/${i.recordId}`}>{i.subjectName || "—"}</Link>
                  </td>
                  <td>
                    {i.deregistrationReason && <div>{i.deregistrationReason}</div>}
                    {i.changes.map((c, n) => (
                      <div key={n}>{describeChange(c)}</div>
                    ))}
                  </td>
                  <td>
                    {i.notes.map((n, k) => (
                      <div key={k}>{n}</div>
                    ))}
                  </td>
                  {readOnly && (
                    <td>
                      {DECISION_LABELS[i.decision] || i.decision}
                      {i.decisionNote && <div>{i.decisionNote}</div>}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {preview && (
        <div className="toolbar">
          <button type="button" className="button-danger" disabled={busy} onClick={() => setConfirmOpen(true)}>
            Приложи избраните (останалите се отлагат)
          </button>
        </div>
      )}

      <ConfirmModal
        open={confirmOpen}
        title="Прилагане на равнението"
        message="Избраните партиди ще бъдат променени. Заличаването на вписване (при прекратено или заличено юридическо лице или при починало или поставено под запрещение физическо лице — субект или возложител) е необратимо."
        confirmLabel="Приложи"
        danger
        busy={busy}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={apply}
      />
    </section>
  );
}
