import { request } from './http';
import type { Organization } from './types/room';

export const organizationApi = {
  get: (signal?: AbortSignal) => request<Organization>('/organization', { signal }),
};