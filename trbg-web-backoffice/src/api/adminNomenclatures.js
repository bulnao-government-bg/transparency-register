import { api } from "./client";

// /api/v1/admin/nomenclatures — само за ADMINISTRATOR (виж SecurityConfig в trbg-app).
export const adminNomenclatures = {
  types: () => api.get("/api/v1/admin/nomenclatures/types", { auth: true }),
  listAll: (type) => api.get(`/api/v1/admin/nomenclatures/${type}`, { auth: true }),
  add: (type, payload) => api.post(`/api/v1/admin/nomenclatures/${type}`, payload, { auth: true }),
  deactivate: (type, id, validUntil) =>
    api.post(`/api/v1/admin/nomenclatures/${type}/${id}/deactivate`, { validUntil }, { auth: true }),
  reorder: (type, id, sortOrder) =>
    api.post(`/api/v1/admin/nomenclatures/${type}/${id}/sort-order`, { sortOrder }, { auth: true }),
};

