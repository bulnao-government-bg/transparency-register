import { api } from "./client";

export const reconciliation = {
  start: () => api.post("/api/v1/reconciliation/runs", undefined, { auth: true }),
  list: () => api.get("/api/v1/reconciliation/runs", { auth: true }),
  get: (id) => api.get(`/api/v1/reconciliation/runs/${id}`, { auth: true }),
  apply: (id, selectedRecordIds) =>
    api.post(`/api/v1/reconciliation/runs/${id}/apply`, { selectedRecordIds }, { auth: true }),
};

export const RUN_STATUS_LABELS = {
  RUNNING: "Изпълнява се",
  PREVIEW_READY: "Готов за преглед",
  APPLIED: "Приложено",
  SUPERSEDED: "Отменено",
  FAILED: "Неуспешно",
};

export const RUN_KIND_LABELS = { MANUAL: "Ръчно", AUTO: "Автоматично" };
