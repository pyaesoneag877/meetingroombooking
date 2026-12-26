import { request } from './http';
import type { PageResponse } from './types/common';
import type { RoomSummary } from './types/room';

export type RoomSearchParams = {
  branchId?: string;
  minCapacity?: number;
  q?: string;
  equipment?: string[];
  availableFrom?: string;
  availableTo?: string;
  page?: number;
  size?: number;
  sort?: string;
};

export const roomsApi = {
  list: (params: RoomSearchParams, signal?: AbortSignal) =>
    request<PageResponse<RoomSummary>>('/rooms', { query: params, signal }),
};