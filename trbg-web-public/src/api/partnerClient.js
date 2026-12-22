import { api } from "./client";

// /api/v1/institution/partner-client — само за INSTITUTION_ADMIN, скоупнато на
// бекенда към собствената институция от JWT сесията. Точно един клиент на институция.
// current() връща 404, ако още няма създаден клиент — тук го превръщаме в null.
export const partnerClient = {
  current: () =>
    api.get("/api/v1/institution/partner-client", { auth: true }).catch((err) => {
      if (err.status === 404) return null;
      throw err;
    }),
  create: () => api.post("/api/v1/institution/partner-client", undefined, { auth: true }),
  rotateSecret: () =>
    api.post("/api/v1/institution/partner-client/rotate-secret", undefined, { auth: true }),
  activate: () => api.post("/api/v1/institution/partner-client/activate", undefined, { auth: true }),
  deactivate: () => api.post("/api/v1/institution/partner-client/deactivate", undefined, { auth: true }),
};
