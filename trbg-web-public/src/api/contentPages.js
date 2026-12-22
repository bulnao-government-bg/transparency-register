import { api } from "./client";

export const contentPages = {
  list: () => api.get("/api/v1/public/content-pages"),
  get: (slug) => api.get(`/api/v1/public/content-pages/${slug}`),
};
