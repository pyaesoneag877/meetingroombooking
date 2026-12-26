import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { branchesApi } from '@/api/branches';
import { organizationApi } from '@/api/organization';
import { queryKeys } from '@/api/query-keys';
import { roomsApi, type RoomSearchParams } from '@/api/rooms';

export function useRoomSearch(params: RoomSearchParams, enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.rooms.list(params),
    queryFn: ({ signal }) => roomsApi.list(params, signal),
    enabled,
    // while the next page or filter loads, the previous result stays on the screen
    placeholderData: keepPreviousData,
  });
}

export function useBranches() {
  return useQuery({
    queryKey: queryKeys.branches,
    queryFn: ({ signal }) => branchesApi.list(signal),
    staleTime: 5 * 60_000,
  });
}

/** The time zone of the organization: only asked for when the clock of a room search needs it. */
export function useOrganization(enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.organization,
    queryFn: ({ signal }) => organizationApi.get(signal),
    enabled,
    staleTime: 10 * 60_000,
  });
}