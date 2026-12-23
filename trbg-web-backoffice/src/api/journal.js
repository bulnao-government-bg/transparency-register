import { api } from "./client";

/** /api/v1/journal — само за ADMINISTRATOR (виж SecurityConfig в trbg-app). Одитен журнал
 * по чл. 12 НОИИСРЕАУ: търсене из журнала на действията + проверка на целостта му. */
export const journal = {
  search: (params) => {
    // POST: филтърът по извършител е ЕГН/ЛНЧ и не бива да попада в адреса.
    const body = Object.fromEntries(Object.entries(params).filter(([, v]) => v !== null && v !== undefined && v !== ""));
    return api.post("/api/v1/journal/search", body, { auth: true });
  },
  eventTypes: () => api.get("/api/v1/journal/event-types", { auth: true }),
  verifyIntegrity: () => api.post("/api/v1/journal/verify-integrity", undefined, { auth: true }),
};
