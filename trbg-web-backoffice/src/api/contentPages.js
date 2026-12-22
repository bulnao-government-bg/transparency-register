import { api } from "./client";

export const contentPages = {
  list: () => api.get("/api/v1/admin/content-pages", { auth: true }),
  get: (slug) => api.get(`/api/v1/admin/content-pages/${slug}`, { auth: true }),
  save: (slug, payload) => api.put(`/api/v1/admin/content-pages/${slug}`, payload, { auth: true }),

  listAttachments: (slug) => api.get(`/api/v1/admin/content-pages/${slug}/attachments`, { auth: true }),
  addAttachment: (slug, payload) =>
    api.post(`/api/v1/admin/content-pages/${slug}/attachments`, payload, { auth: true }),
  deleteAttachment: (slug, id) =>
    api.delete(`/api/v1/admin/content-pages/${slug}/attachments/${id}`, { auth: true }),
};
