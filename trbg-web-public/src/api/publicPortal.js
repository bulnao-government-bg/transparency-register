import { api } from "./client";

export const publicPortal = {
  byRegistrationNumber: (number) =>
    api.get(`/api/v1/public/registry-entries?registrationNumber=${encodeURIComponent(number)}`),
  byNationalId: (nationalId) =>
    api.get(`/api/v1/public/registry-entries?nationalId=${encodeURIComponent(nationalId)}`),
  byRegistrationCode: (code) =>
    api.get(`/api/v1/public/registry-entries?registrationCode=${encodeURIComponent(code)}`),
  /** Разширено търсене — комбинирани критерии (И). Празните полета не се изпращат. */
  search: (params) => {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => {
      if (v != null && String(v).trim() !== "") qs.set(k, String(v).trim());
    });
    return api.get(`/api/v1/public/registry-entries/search?${qs.toString()}`);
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
