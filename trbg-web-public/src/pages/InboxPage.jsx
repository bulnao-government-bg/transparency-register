import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import FormError from "../components/FormError";
import { registryRecords } from "../api/registryRecords";
import { notifications } from "../api/notifications";
import { usePageHeader } from "../components/PageHeaderContext";

const CHANNEL_LABELS = {
  EMAIL: "Е-поща",
  INTERNAL_INBOX: "Вътрешно",
};

/**
 * Вътрешна пощенска кутия — известията се пазят по партида (М10), не по акаунт директно;
 * тук ги агрегираме по всички партиди на текущия представител на интереси (може да има
 * повече от една — виж "Моите регистрации"). "Прочетено" е per-акаунт (виж бекенда) —
 * маркира се при отваряне на реда, не автоматично при зареждане на списъка.
 */
export default function InboxPage() {
  usePageHeader("Съобщения", "Вътрешна пощенска кутия");
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([
      registryRecords
        .findMine()
        .then((records) =>
          Promise.all(records.map((r) => notifications.byRegistryRecord(r.id).catch(() => [])))
        )
        .then((lists) => lists.flat()),
      notifications.withoutTarget().catch(() => []),
    ])
      .then(([byRecord, targetless]) => {
        const flat = [...byRecord, ...targetless].sort((a, b) => new Date(b.sentAt) - new Date(a.sentAt));
        setItems(flat);
      })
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
      {loading && <p>Зареждане...</p>}
      {error && <FormError>{error}</FormError>}
      {!loading && unreadCount > 0 && (
        <p className="notice notice-info">Имате {unreadCount} непрочетени съобщения.</p>
      )}

      <div className="card">
        <table className="results-table">
          <thead>
            <tr>
              <th></th>
              <th>Получено</th>
              <th>Канал</th>
              <th>Тема</th>
              <th>Съдържание</th>
              <th>Партида</th>
            </tr>
          </thead>
          <tbody>
            {items.length === 0 && !loading && (
              <tr>
                <td colSpan={6}>Нямате съобщения.</td>
              </tr>
            )}
            {items.map((n) => (
              <tr
                key={n.id}
                className={n.read ? undefined : "notification-unread"}
                onClick={() => openMessage(n)}
              >
                <td aria-hidden="true">{n.read ? "" : "●"}</td>
                <td className="mono">{new Date(n.sentAt).toLocaleString("bg-BG")}</td>
                <td>{CHANNEL_LABELS[n.channel] || n.channel}</td>
                <td>{n.subject}</td>
                <td>{n.body}</td>
                <td>
                  {n.registryRecordId && (
                    <Link to={`/account/registrations/${n.registryRecordId}`} onClick={(e) => e.stopPropagation()}>
                      Отвори партидата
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
