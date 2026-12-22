import { api } from "./client";

// /api/v1/notifications (М10) — вътрешната пощенска кутия се чете по партида (registryRecordId),
// не по акаунт директно; за представител на интереси с няколко партиди агрегираме по всяка.
export const notifications = {
  byRegistryRecord: (registryRecordId) =>
    api.get(`/api/v1/notifications/by-registry-record/${registryRecordId}`, { auth: true }),
  markRead: (notificationId) => api.post(`/api/v1/notifications/${notificationId}/read`, undefined, { auth: true }),
  unreadCount: () => api.get("/api/v1/notifications/unread-count", { auth: true, silent: true }),
  // Известия без изрична цел — видими за всеки логнат потребител.
  withoutTarget: () => api.get("/api/v1/notifications/without-target", { auth: true }),
};
