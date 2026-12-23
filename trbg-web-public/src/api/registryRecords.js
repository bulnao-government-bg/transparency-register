import { api } from "./client";

export const registryRecords = {
  submitNaturalPerson: (payload) =>
    api.post("/api/v1/registry-records/natural-persons", payload, { auth: true }),
  submitLegalEntity: (payload) =>
    api.post("/api/v1/registry-records/legal-entities", payload, { auth: true }),
  findById: (id) => api.get(`/api/v1/registry-records/${id}`, { auth: true }),
  issueCertificate: (id) => api.post(`/api/v1/registry-records/${id}/certificate`, undefined, { auth: true }),
  // PDF на удостоверението (Приложение А дизайн) — виж SelfServiceCertificateController#downloadCertificatePdf
  // (M06). api.raw, за да остане blob, не JSON.
  downloadCertificatePdf: (id) => api.raw(`/api/v1/registry-records/${id}/certificate/pdf`, { auth: true }),
  findMine: () => api.get("/api/v1/registry-records/mine", { auth: true }),
  updateParticulars: (id, payload) =>
    api.put(`/api/v1/registry-records/${id}/particulars`, payload, { auth: true }),
  addDraftActs: (id, payload) =>
    api.post(`/api/v1/registry-records/${id}/draft-acts`, payload, { auth: true }),
  // Заявление за заличаване по чл. 16, ал. 1 ЗППИ — виж DeregistrationRequestController (M02), docs/deregistration.md.
  deregistrationRequest: (id) => api.get(`/api/v1/registry-records/${id}/deregistration-request`, { auth: true }),
  startDeregistration: (id) =>
    api.post(`/api/v1/registry-records/${id}/deregistration-request`, undefined, { auth: true }),
  previewDeregistration: (id, signerIdentifier) =>
    api.raw(`/api/v1/registry-records/${id}/deregistration-request/preview`, {
      method: "POST",
      body: { signer: signerIdentifier },
      auth: true,
    }),
  submitDeregistration: (id, payload) =>
    api.post(`/api/v1/registry-records/${id}/deregistration-request/submit`, payload, { auth: true }),
  withdrawDeregistration: (id) =>
    api.post(`/api/v1/registry-records/${id}/deregistration-request/withdraw`, undefined, { auth: true }),
  // Зарязване на собствена недовършена чернова (DRAFT) — виж RegistryRecordController#discardDraft.
  discardDraft: (id) => api.del(`/api/v1/registry-records/${id}`, { auth: true }),
  submitDeclaration: (registryRecordId, payload) =>
    api.post(`/api/v1/registry-records/${registryRecordId}/declaration`, payload, { auth: true }),
  // Предварителен PDF преглед на декларацията (примерен текст + dev-mock печат) — виж
  // DeclarationController#preview (M02). api.raw, за да остане blob, не JSON.
  previewDeclaration: (registryRecordId, signerIdentifier) =>
    api.raw(`/api/v1/registry-records/${registryRecordId}/declaration/preview`, {
      method: "POST",
      body: { signer: signerIdentifier },
      auth: true,
    }),
  // Кои представляващи трябва да подпишат (виж DeclarationController#requirement).
  signingRequirement: (registryRecordId) =>
    api.get(`/api/v1/registry-records/${registryRecordId}/declaration/requirement`, { auth: true }),
  // Всички декларирани проекти на актове от вписани партиди — за picker-а при
  // вписване на среща (М04), вместо свободен текст (виж NewMeetingPage.jsx).
  listDeclaredDraftActs: () => api.get("/api/v1/registry-records/draft-acts", { auth: true }),
};

