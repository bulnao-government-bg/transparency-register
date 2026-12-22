import { api } from "./client";

/** /api/v1/journal — само за ADMINISTRATOR (виж SecurityConfig в trbg-app). Одитен журнал
 * по чл. 12 НОИИСРЕАУ: търсене из журнала на действията + проверка на целостта му. */
export const journal = {
  search: (params) => {
    const query = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => {
      if (value !== null && value !== undefined && value !== "") {
        query.set(key, value);
      }
    });
    return api.get(`/api/v1/journal?${query.toString()}`, { auth: true });
  },
  eventTypes: () => api.get("/api/v1/journal/event-types", { auth: true }),
  verifyIntegrity: () => api.post("/api/v1/journal/verify-integrity", undefined, { auth: true }),
};
