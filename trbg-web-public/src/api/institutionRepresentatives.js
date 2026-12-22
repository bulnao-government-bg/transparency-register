import { api } from "./client";

// /api/v1/institution/representatives — само за INSTITUTION_ADMIN. Органът се взима от
// сесията на бекенда (InstitutionRepresentativesController, M01). CSV се тегли през api.raw
// (blob), а всяко изтегляне се записва в одитния журнал.
export const institutionRepresentatives = {
  list: () => api.get("/api/v1/institution/representatives", { auth: true }),
  downloadCsv: () => api.raw("/api/v1/institution/representatives/export.csv", { auth: true }),
};
