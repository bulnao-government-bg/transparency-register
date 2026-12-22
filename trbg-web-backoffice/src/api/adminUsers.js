import { api } from "./client";

// /api/v1/admin/users — само за ADMINISTRATOR (виж SecurityConfig в trbg-app).
export const adminUsers = {
  list: (status) => api.get(`/api/v1/admin/users${status ? `?status=${status}` : ""}`, { auth: true }),
  pending: () => api.get("/api/v1/admin/users/pending", { auth: true }),
  approve: (id) => api.post(`/api/v1/admin/users/${id}/approve`, undefined, { auth: true }),
  reject: (id, reason) => api.post(`/api/v1/admin/users/${id}/reject`, { reason }, { auth: true }),
  activate: (id) => api.post(`/api/v1/admin/users/${id}/activate`, undefined, { auth: true }),
  deactivate: (id) => api.post(`/api/v1/admin/users/${id}/deactivate`, undefined, { auth: true }),
  provision: (payload) => api.post("/api/v1/admin/users", payload, { auth: true }),
  update: (id, payload) => api.put(`/api/v1/admin/users/${id}`, payload, { auth: true }),
  downloadAuthorizationDocument: (id) =>
    api.raw(`/api/v1/admin/users/${id}/authorization-document`, { auth: true }),
};
