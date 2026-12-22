import { api } from "./client";

// /api/v1/admin/partner-clients — само за ADMINISTRATOR (виж SecurityConfig в trbg-app).
export const adminPartnerClients = {
  list: () => api.get("/api/v1/admin/partner-clients", { auth: true }),
  deactivate: (clientId) =>
    api.post(`/api/v1/admin/partner-clients/${clientId}/deactivate`, undefined, { auth: true }),
};
