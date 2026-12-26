import { request } from './http';
import type { PageResponse } from './types/common';
import type { Branch } from './types/room';

export const branchesApi = {
  // an organization has a handful of branches: one page of the largest size holds them all
  list: (signal?: AbortSignal) =>
    request<PageResponse<Branch>>('/branches', { query: { size: 100, sort: 'branchName,asc' }, signal }),
};