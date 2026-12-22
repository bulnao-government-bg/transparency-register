import { useEffect, useState } from "react";
import FormError from "../components/FormError";
import { Link } from "react-router-dom";
import { notifications } from "../api/notifications";

/** Служебна пощенска кутия — известия по вътрешна роля (напр. "нова партида очаква
 * преглед"), не по партида — виж {@code NotificationTarget.ForRole}. "Прочетено" е
 * per-акаунт, маркира се при отваряне на реда. */
export default function NotificationsPage() {
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([notifications.workQueue(), notifications.withoutTarget().catch(() => [])])
      .then(([queue, targetless]) =>
        setItems([...queue, ...targetless].sort((a, b) => new Date(b.sentAt) - new Date(a.sentAt)))
      )
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  function openMessage(n) {
    if (n.read) return;
    setItems((prev) => prev.map((it) => (it.id === n.id ? { ...it, read: true } : it)));
    notifications.markRead(n.id).catch(() => {
      // неуспешно маркиране — при следващо зареждане пак ще се покаже като непрочетено
    });
  }

  const unreadCount = items.filter((n) => !n.read).length;

  return (
    <section>
      <h1>Съобщения</h1>
      {loading && <p>Зареждане...</p>}
      {error && <FormError>{error}</FormError>}
      {!loading && unreadCount > 0 && <p className="notice notice-info">{unreadCount} непрочетени.</p>}

      <div className="card">
        <table className="results-table">
          <thead>
            <tr>
              <th></th>
              <th>Получено</th>
              <th>Тема</th>
              <th>Съдържание</th>
              <th>Партида</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !loading && (
              <tr>
                <td colSpan={5}>Няма съобщения.</td>
              </tr>
            )}
            {items.map((n) => (
              <tr key={n.id} className={n.read ? undefined : "notification-unread"} onClick={() => openMessage(n)}>
                <td aria-hidden="true">{n.read ? "" : "●"}</td>
                <td className="mono">{new Date(n.sentAt).toLocaleString("bg-BG")}</td>
                <td>{n.subject}</td>
                <td>{n.body}</td>
                <td>
                  {n.registryRecordId && (
                    <Link to={`/registry-records/${n.registryRecordId}`} onClick={(e) => e.stopPropagation()}>
                      {n.registryRecordId.substring(0, 8)}…
                    </Link>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
