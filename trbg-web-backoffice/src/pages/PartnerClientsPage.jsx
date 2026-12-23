import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { adminPartnerClients } from "../api/adminPartnerClients";
import { useAuthorityBodyName } from "../hooks/useAuthorityBodyName";

function formatDateTime(value) {
  return value ? new Date(value).toLocaleString("bg-BG") : "Никога";
}

export default function PartnerClientsPage() {
  const authorityBodyName = useAuthorityBodyName();
  const [clients, setClients] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  function refresh() {
    setLoading(true);
    adminPartnerClients
      .list()
      .then(setClients)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  async function deactivate(clientId) {
    if (!window.confirm(`Спиране на достъпа на партньорския API клиент ${clientId}? Тайната му се обезсилва — за нов достъп институцията трябва да я ротира.`)) return;
    setBusy(true);
    setError(null);
    try {
      await adminPartnerClients.deactivate(clientId);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <h1>Партньорски API клиенти</h1>
      <p className="lead">
        Издадени API ключове (client-credentials) на органите по чл. 5 за машинен достъп до срещи и проекти на
        актове. Само преглед и аварийно спиране на достъп — създаването/ротацията на ключа е задача на
        Администратора на съответната институция.
      </p>
      {error && <FormError>{error}</FormError>}
      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <div className="card">
          <table className="results-table">
            <thead>
              <tr>
                <th>Институция</th>
                <th>Client ID</th>
                <th>Активен</th>
                <th>Издаден на</th>
                <th>Последна ротация на тайната</th>
                <th>Последно използван</th>
                <th>Действия</th>
              </tr>
            </thead>
            <tbody>
              {clients.length === 0 && (
                <tr>
                  <td colSpan={7}>Няма издадени партньорски API клиенти.</td>
                </tr>
              )}
              {clients.map((c) => (
                <tr key={c.clientId}>
                  <td>{authorityBodyName(c.authorityBodyCode)}</td>
                  <td>{c.clientId}</td>
                  <td>{c.active ? "Да" : "Не"}</td>
                  <td>{formatDateTime(c.createdAt)}</td>
                  <td>{formatDateTime(c.secretRotatedAt)}</td>
                  <td>{formatDateTime(c.lastUsedAt)}</td>
                  <td className="row-actions">
                    {c.active && (
                      <button type="button" disabled={busy} onClick={() => deactivate(c.clientId)}>
                        Спри достъпа
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
