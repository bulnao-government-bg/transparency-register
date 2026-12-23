import { api } from "./client";

// /api/v1/notifications (М10) — вътрешната пощенска кутия се чете по партида (registryRecordId),
// не по акаунт директно; /inbox връща наведнъж съобщенията по всички партиди на потребителя
// и известията без изрична цел.
export const notifications = {
  inbox: () => api.get("/api/v1/notifications/inbox", { auth: true }),
  markRead: (notificationId) => api.post(`/api/v1/notifications/${notificationId}/read`, undefined, { auth: true }),
  unreadCount: () => api.get("/api/v1/notifications/unread-count", { auth: true, silent: true }),
};
