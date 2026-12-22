import { useEffect, useState } from "react";
import { notifications } from "../api/notifications";

/**
 * Брой непрочетени съобщения за баджа в навигацията (М10). Poll на 60 сек + refetch при
 * връщане на фокус върху таба; при скрит таб focus-ът не се вдига, така че няма ненужен
 * трафик. Баджът се самокоригира до минута — маркирането като прочетено не се синхронизира
 * тук нарочно (виж InboxPage).
 */
export function useUnreadMessages(enabled) {
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    const refresh = () =>
      notifications
        .unreadCount()
        .then((r) => {
          if (!cancelled) setCount(r.count ?? 0);
        })
        .catch(() => {});
    refresh();
    const timer = setInterval(refresh, 60_000);
    window.addEventListener("focus", refresh);
    return () => {
      cancelled = true;
      clearInterval(timer);
      window.removeEventListener("focus", refresh);
    };
  }, [enabled]);

  return count;
}
