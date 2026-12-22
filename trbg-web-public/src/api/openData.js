import { api, API_BASE_URL } from "./client";

export const openData = {
  catalog: () => api.get("/api/v1/open-data/catalog"),
  downloadUrl: (path) => `${API_BASE_URL}${path}`,
};
