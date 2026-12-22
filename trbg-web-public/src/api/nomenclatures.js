import { api } from "./client";

// Публичен ендпойнт (М11) — не изисква вход, виж SecurityConfig в trbg-app.
export const nomenclatures = {
  byType: (type) => api.get(`/api/v1/nomenclatures/${type}`),
};
