import { api } from "./client";

export const reviewQueue = {
  list: () => api.get("/api/v1/review-queue", { auth: true }),
  approve: (registryRecordId) =>
    api.post(`/api/v1/registry-records/${registryRecordId}/approve`, undefined, { auth: true }),
  requestCorrections: (registryRecordId, instructions) =>
    api.post(`/api/v1/registry-records/${registryRecordId}/request-corrections`, { instructions }, { auth: true }),
  deregisterOfficially: (registryRecordId, reason) =>
    api.post(`/api/v1/registry-records/${registryRecordId}/deregister-officially`, { reason }, { auth: true }),
  // Заявления за заличаване по чл. 16, ал. 1 ЗППИ (М02) — docs/deregistration.md.
  approveDeregistration: (requestId) =>
    api.post(`/api/v1/review-queue/deregistration-requests/${requestId}/approve`, undefined, { auth: true }),
  requestDeregistrationCorrections: (requestId, instructions) =>
    api.post(`/api/v1/review-queue/deregistration-requests/${requestId}/request-corrections`, { instructions }, { auth: true }),
  listDeregistrationDocuments: (requestId) =>
    api.get(`/api/v1/review-queue/deregistration-requests/${requestId}/documents`, { auth: true }),
  downloadDeregistrationDocument: (requestId, documentId) =>
    api.raw(
      `/api/v1/review-queue/deregistration-requests/${requestId}/documents/${encodeURIComponent(documentId)}`,
      { auth: true }
    ),
  enforceDeadlines: () => api.post("/api/v1/review-queue/enforce-deadlines", undefined, { auth: true }),
  listDeclarationDocuments: (registryRecordId) =>
    api.get(`/api/v1/registry-records/${registryRecordId}/declaration/documents`, { auth: true }),
  downloadDeclarationDocument: (registryRecordId, documentId) =>
    api.raw(
      `/api/v1/registry-records/${registryRecordId}/declaration/documents/${encodeURIComponent(documentId)}`,
      { auth: true }
    ),
};
