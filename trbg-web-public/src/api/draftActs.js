import { api } from "./client";

// /api/v1/draft-acts (М05, законодателен отпечатък) — обвързване на срещи с публикувани
// проекти на актове по чл. 11 от Наредбата. Достъпно за CALENDAR_USER и
// INSTITUTION_ADMIN наравно (виж SecurityConfig.DRAFT_ACT_ROLES).
export const draftActs = {
  // Институционален списък по подразбиране (само проектите, регистрирани от органа по чл. 5 на
  // текущата сесия — виж DraftActController коментара за "общ пул на институцията").
  list: () => api.get("/api/v1/draft-acts", { auth: true }),
  // Глобалният регистър, през всички институции — само за picker-а при свързване акт↔среща
  // (Q10 от grilling сесията: свързването трябва да достига и до чужди институции).
  listAll: () => api.get("/api/v1/draft-acts?scope=all", { auth: true }),
  // Обратната посока по чл. 11, ал. 2 — кои проекти реферират дадена среща.
  listForMeeting: (meetingNumber) =>
    api.get(`/api/v1/draft-acts?linkedMeetingNumber=${encodeURIComponent(meetingNumber)}`, { auth: true }),
  findById: (id) => api.get(`/api/v1/draft-acts/${id}`, { auth: true }),
  footprint: (id) => api.get(`/api/v1/draft-acts/${id}/footprint`, { auth: true }),
  register: (payload) => api.post("/api/v1/draft-acts", payload, { auth: true }),
  linkMeeting: (draftActId, meetingNumber) =>
    api.post(`/api/v1/draft-acts/${draftActId}/link-meeting`, { meetingNumber }, { auth: true }),
  unlinkMeeting: (draftActId, meetingNumber) =>
    api.raw(`/api/v1/draft-acts/${draftActId}/link-meeting/${encodeURIComponent(meetingNumber)}`, {
      method: "DELETE",
      auth: true,
    }),
};
