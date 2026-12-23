import { api } from "./client";

export const publicPortal = {
  byRegistrationNumber: (number) =>
    api.get(`/api/v1/public/registry-entries?registrationNumber=${encodeURIComponent(number)}`),
  byRegistrationCode: (code) =>
    api.get(`/api/v1/public/registry-entries?registrationCode=${encodeURIComponent(code)}`),
  searchByName: (query) =>
    api.get(`/api/v1/public/registry-entries?name=${encodeURIComponent(query)}`),
  /** Разширено търсене — комбинирани критерии (И). POST, за да не попада ЕГН/ЛНЧ в адреса. */
  search: (params) => {
    const body = {};
    Object.entries(params).forEach(([k, v]) => {
      if (v != null && String(v).trim() !== "") body[k] = String(v).trim();
    });
    return api.post("/api/v1/public/registry-entries/search", body);
  },
  byPolicyAreaCode: (code) =>
    api.get(`/api/v1/public/registry-entries?policyAreaCode=${encodeURIComponent(code)}`),
  byAreaOfInterestCode: (code) =>
    api.get(`/api/v1/public/registry-entries?areaOfInterestCode=${encodeURIComponent(code)}`),
  history: (number) =>
    api.get(`/api/v1/public/registry-entries/${encodeURIComponent(number)}/history`),
  meetingsForEntry: (number) =>
    api.get(`/api/v1/public/registry-entries/${encodeURIComponent(number)}/meetings`),
  /** Календар на орган — филтри, подредба и страници на сървъра (PagedResult). Празните не се изпращат. */
  searchMeetings: (params) => {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => {
      if (v != null && String(v).trim() !== "") qs.set(k, String(v).trim());
    });
    return api.get(`/api/v1/public/meetings/search?${qs.toString()}`);
  },
  meetingByNumber: (number) =>
    api.get(`/api/v1/public/meetings/${encodeURIComponent(number)}`),
  meetingChain: (number) =>
    api.get(`/api/v1/public/meetings/${encodeURIComponent(number)}/chain`),
  footprint: (draftActId) =>
    api.get(`/api/v1/public/draft-acts/${encodeURIComponent(draftActId)}/footprint`),
  verifyCertificate: (code) =>
    api.get(`/api/v1/public/certificates/${encodeURIComponent(code)}`),
};
