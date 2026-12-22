import { api } from "./client";

export const notifications = {
  byRegistryRecord: (registryRecordId) =>
    api.get(`/api/v1/notifications/by-registry-record/${registryRecordId}`, { auth: true }),
  workQueue: () => api.get("/api/v1/notifications/work-queue", { auth: true }),
  unreadCount: () => api.get("/api/v1/notifications/unread-count", { auth: true, silent: true }),
  // Известия без изрична цел — видими за всеки логнат потребител.
  withoutTarget: () => api.get("/api/v1/notifications/without-target", { auth: true }),
  markRead: (notificationId) => api.post(`/api/v1/notifications/${notificationId}/read`, undefined, { auth: true }),
  send: (payload) => api.post("/api/v1/notifications", payload, { auth: true }),
  // Шаблони и изходящи е-писма — само ADMINISTRATOR (SecurityConfig).
  listTemplates: () => api.get("/api/v1/notification-templates", { auth: true }),
  updateTemplate: (code, payload) =>
    api.put(`/api/v1/notification-templates/${encodeURIComponent(code)}`, payload, { auth: true }),
  outgoingEmails: ({ status, page, size }) => {
    const query = new URLSearchParams({ page: String(page), size: String(size) });
    if (status) query.set("status", status);
    return api.get(`/api/v1/notifications/emails?${query.toString()}`, { auth: true });
  },
};
