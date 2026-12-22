import { api } from "./client";

export const meetings = {
  submit: (payload) => api.post("/api/v1/meetings", payload, { auth: true }),
  amend: (id, payload) => api.post(`/api/v1/meetings/${id}/amend`, payload, { auth: true }),
  findById: (id) => api.get(`/api/v1/meetings/${id}`, { auth: true }),
  findByNumber: (number) => api.get(`/api/v1/meetings/by-number/${encodeURIComponent(number)}`, { auth: true }),
  list: (authorityBodyCode) =>
    api.get(
      authorityBodyCode
        ? `/api/v1/meetings?authorityBodyCode=${encodeURIComponent(authorityBodyCode)}`
        : "/api/v1/meetings",
      { auth: true }
    ),
};
