import type { RoomSearchParams } from './rooms';

/** One place for the keys of the cache, so that a screen can later refresh exactly what it changed. */
export const queryKeys = {
  organization: ['organization'] as const,
  branches: ['branches'] as const,
  rooms: {
    all: ['rooms'] as const,
    list: (params: RoomSearchParams) => ['rooms', 'list', params] as const,
  },
};