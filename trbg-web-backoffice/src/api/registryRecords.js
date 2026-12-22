import { api } from "./client";

export const registryRecords = {
  findById: (id) => api.get(`/api/v1/registry-records/${id}`, { auth: true }),
};
