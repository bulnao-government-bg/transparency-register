import { api } from "./client";

/**
 * Проекти на актове (М05) — за администраторския екран „Проекти на актове".
 * `scope=all` е глобалният регистър (ADMINISTRATOR няма институция по чл. 5).
 * Разкачането след 3-дневния прозорец е позволено само за ADMINISTRATOR
 * (виж DraftActService#unlink).
 */
export const draftActs = {
  listAll: () => api.get("/api/v1/draft-acts?scope=all", { auth: true }),
  unlinkMeeting: (id, meetingNumber) =>
    api.delete(`/api/v1/draft-acts/${id}/link-meeting/${encodeURIComponent(meetingNumber)}`, { auth: true }),
};
