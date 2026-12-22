import { api } from "./client";

export const reporting = {
  statistics: (from, to) =>
    api.get(`/api/v1/reporting/statistics?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`, {
      auth: true,
    }),
  reviewDeadlines: () => api.get("/api/v1/reporting/deadlines/review-queue", { auth: true }),
  lateMeetings: () => api.get("/api/v1/reporting/deadlines/late-meetings", { auth: true }),
  contactCounts: (from, to) =>
    api.get(
      `/api/v1/reporting/control/contact-counts?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`,
      { auth: true }
    ),
  attendeesWithoutRegistrationNumber: () =>
    api.get("/api/v1/reporting/control/attendees-without-registration-number", { auth: true }),
};
