import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import FormError from "../components/FormError";
import { reconciliation, RUN_KIND_LABELS, RUN_STATUS_LABELS } from "../api/reconciliation";

function formatDateTime(value) {
  return value ? new Date(value).toLocaleString("bg-BG") : "";
}

export default function ReconciliationPage() {
  const [runs, setRuns] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const load = useCallback(() => {
    return reconciliation
      .list()
      .then(setRuns)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  // Опреснява на 3 s само докато има пускане в състояние RUNNING.
  const anyRunning = runs.some((r) => r.status === "RUNNING");
  useEffect(() => {
    if (!anyRunning) return undefined;
    const timer = setInterval(load, 3000);
    return () => clearInterval(timer);
  }, [anyRunning, load]);

  async function handleStart() {
    setBusy(true);
    setError(null);
    try {
      await reconciliation.start();
      await load();
    } catch (err) {
      setError(err.message); // 409 — „Вече тече равнение.“
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1>Равнение с външни регистри</h1>
      <div className="toolbar">
        <button type="button" onClick={handleStart} disabled={busy}>
          Пробно равнение
        </button>
      </div>
      {error && <FormError>{error}</FormError>}
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Дата</th>
                <th>Вид</th>
                <th>Стартирал</th>
                <th>Статус</th>
                <th>За действие</th>
              </tr>
            </thead>
            <tbody>
              {runs.length === 0 && (
                <tr>
                  <td colSpan={5}>Няма пускания.</td>
                </tr>
              )}
              {runs.map((r) => (
                <tr key={r.id}>
                  <td>
                    <Link to={`/reconciliation/${r.id}`}>{formatDateTime(r.startedAt)}</Link>
                  </td>
                  <td>{RUN_KIND_LABELS[r.kind] || r.kind}</td>
                  <td>{r.startedBy}</td>
                  <td>
                    {RUN_STATUS_LABELS[r.status] || r.status}
                    {r.status === "RUNNING" && `… ${r.processed} от ${r.total}`}
                  </td>
                  <td>{r.status === "RUNNING" ? "" : r.actionableCount}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
