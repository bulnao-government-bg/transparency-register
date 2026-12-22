import { Fragment, useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import FormError from "../components/FormError";
import StatusBadge from "../components/StatusBadge";
import { notifications } from "../api/notifications";

const PAGE_SIZE = 50;

const STATUS = {
  PENDING: { label: "Чака изпращане", tone: "warning" },
  SENT: { label: "Изпратено", tone: "success" },
  FAILED: { label: "Неуспешно", tone: "error" },
};

/**
 * Изходящи е-писма — само ADMINISTRATOR. Всички EMAIL уведомления с получател и статус,
 * включително тези без партида (напр. отказ на заявка, писма до присъствали на среща),
 * които не се виждат в никоя вътрешна кутия. PENDING, останал дълго, е изгубена доставка
 * (рестарт преди изпращане). Филтърът и страницата са в URL.
 */
export default function OutgoingEmailsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const status = searchParams.get("status") || "";
  const page = Number(searchParams.get("page")) || 0;
  const [result, setResult] = useState({ items: [], totalCount: 0, page: 0, size: PAGE_SIZE });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [expandedId, setExpandedId] = useState(null);

  useEffect(() => {
    setLoading(true);
    setError(null);
    notifications
      .outgoingEmails({ status, page, size: PAGE_SIZE })
      .then(setResult)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, [status, page]);

  function update(next) {
    const p = new URLSearchParams(searchParams);
    Object.entries(next).forEach(([key, value]) => {
      if (value === "" || value === 0) p.delete(key);
      else p.set(key, String(value));
    });
    setSearchParams(p);
  }

  const totalPages = Math.max(1, Math.ceil(result.totalCount / PAGE_SIZE));

  return (
    <section>
      <h1>Изходящи е-писма</h1>
      <p className="lead">
        Всички изпратени и неуспешни е-писма на системата. Неуспешните не се изпращат повторно автоматично.
      </p>

      <div className="search-form">
        <select value={status} onChange={(e) => update({ status: e.target.value, page: 0 })} aria-label="Статус">
          <option value="">Всички статуси</option>
          {Object.entries(STATUS).map(([value, { label }]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </div>

      {error && <FormError>{error}</FormError>}

      {loading ? (
        <p>Зареждане…</p>
      ) : (
        <>
          <div className="card">
            <table className="results-table">
              <thead>
                <tr>
                  <th>Дата/час</th>
                  <th>Получател</th>
                  <th>Тема</th>
                  <th>Статус</th>
                </tr>
              </thead>
              <tbody>
                {result.items.length === 0 && (
                  <tr>
                    <td colSpan={4}>Няма е-писма.</td>
                  </tr>
                )}
                {result.items.map((n) => {
                  const isExpanded = expandedId === n.id;
                  const s = STATUS[n.status] || { label: n.status, tone: "neutral" };
                  return (
                    <Fragment key={n.id}>
                      <tr
                        className="clickable-row"
                        role="button"
                        tabIndex={0}
                        aria-expanded={isExpanded}
                        aria-label={`${isExpanded ? "Скрий" : "Покажи"} писмото до ${n.recipientAddress}`}
                        onClick={() => setExpandedId(isExpanded ? null : n.id)}
                        onKeyDown={(e) => {
                          if (e.target !== e.currentTarget) return;
                          if (e.key === "Enter" || e.key === " ") {
                            e.preventDefault();
                            setExpandedId(isExpanded ? null : n.id);
                          }
                        }}
                      >
                        <td className="mono">{new Date(n.sentAt).toLocaleString("bg-BG")}</td>
                        <td>{n.recipientAddress}</td>
                        <td>{n.subject}</td>
                        <td>
                          <StatusBadge label={s.label} tone={s.tone} />
                        </td>
                      </tr>
                      {isExpanded && (
                        <tr>
                          <td colSpan={4}>
                            {n.failureReason && (
                              <p className="notice notice-warn">Причина: {n.failureReason}</p>
                            )}
                            {n.templateCode && <p className="mono">Шаблон: {n.templateCode}</p>}
                            <pre style={{ whiteSpace: "pre-wrap", margin: 0, fontSize: "0.85rem" }}>{n.body}</pre>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
          <div className="row-actions">
            <button type="button" disabled={result.page === 0} onClick={() => update({ page: result.page - 1 })}>
              ← Предишна
            </button>
            <span>
              Страница {result.page + 1} от {totalPages} ({result.totalCount} записа)
            </span>
            <button
              type="button"
              disabled={result.page + 1 >= totalPages}
              onClick={() => update({ page: result.page + 1 })}
            >
              Следваща →
            </button>
          </div>
        </>
      )}
    </section>
  );
}
