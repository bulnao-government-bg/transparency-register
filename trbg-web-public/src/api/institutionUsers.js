import { api } from "./client";

// /api/v1/institution/users — само за INSTITUTION_ADMIN, скоупнато на бекенда
// към собствената институция от JWT сесията (не от клиента).
export const institutionUsers = {
  list: () => api.get("/api/v1/institution/users", { auth: true }),
  create: (payload) => api.post("/api/v1/institution/users", payload, { auth: true }),
  update: (id, payload) => api.put(`/api/v1/institution/users/${id}`, payload, { auth: true }),
  activate: (id) => api.post(`/api/v1/institution/users/${id}/activate`, undefined, { auth: true }),
  deactivate: (id) => api.post(`/api/v1/institution/users/${id}/deactivate`, undefined, { auth: true }),
};
