import { api } from "./client";

/**
 * Помощни справки за autofill при "Вписване в регистъра" (RegistryLookupsController,
 * trbg-m01) — НЕ променят регистъра. И двете грациозно връщат {found:false} при грешка/
 * недостъпност на външната система вместо да хвърлят — виж бекенд коментарите.
 */
export const registryLookups = {
  commercialRegister: (eik) =>
    api.get(`/api/v1/registry-lookups/commercial-register?eik=${encodeURIComponent(eik)}`, { auth: true }),
  naturalPerson: (identifier, identifierType) =>
    api.get(
      `/api/v1/registry-lookups/natural-person?identifier=${encodeURIComponent(identifier)}` +
        `&identifierType=${encodeURIComponent(identifierType)}`,
      { auth: true },
    ),
  publicConsultation: (number) =>
    api.get(`/api/v1/registry-lookups/public-consultations?number=${encodeURIComponent(number)}`, { auth: true }),
  parliamentBill: (signature) =>
    api.get(`/api/v1/registry-lookups/parliament-bill?signature=${encodeURIComponent(signature)}`, { auth: true }),
};
