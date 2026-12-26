import type { RoomSearchParams } from '@/api/rooms';
import { isValidDate, isValidTime, zonedToUtc } from '@/lib/zoned-time';
import { filterableIcons } from './equipment-icons';

export const PAGE_SIZE = 12;

export const SORT_OPTIONS = [
  { value: 'roomName,asc', label: 'Name (A–Z)' },
  { value: 'capacity,asc', label: 'Capacity (smallest first)' },
  { value: 'capacity,desc', label: 'Capacity (largest first)' },
] as const;

export type RoomSort = (typeof SORT_OPTIONS)[number]['value'];
export const DEFAULT_SORT: RoomSort = 'roomName,asc';

export interface RoomFilters {
  q: string;
  branchId: string;
  /** Digits only, or empty. */
  minCapacity: string;
  equipment: string[];
  /** The three together ask for the rooms that are free: "2030-06-03", "09:00", "10:00". */
  date: string;
  from: string;
  to: string;
  sort: RoomSort;
  page: number;
}

/** Reads the address bar; whatever cannot be right is dropped instead of being sent to the server. */
export function parseFilters(params: URLSearchParams): RoomFilters {
  const known = new Set(filterableIcons);
  const capacity = params.get('minCapacity') ?? '';
  const date = params.get('date') ?? '';
  const from = params.get('from') ?? '';
  const to = params.get('to') ?? '';
  const sort = params.get('sort') ?? '';
  const page = Number.parseInt(params.get('page') ?? '0', 10);
  return {
    q: params.get('q') ?? '',
    branchId: params.get('branchId') ?? '',
    minCapacity: /^[1-9]\d{0,3}$/.test(capacity) ? capacity : '',
    equipment: [...new Set(params.getAll('equipment'))].filter((key) => known.has(key)).sort(),
    date: isValidDate(date) ? date : '',
    from: isValidTime(from) ? from : '',
    to: isValidTime(to) ? to : '',
    sort: SORT_OPTIONS.find((option) => option.value === sort)?.value ?? DEFAULT_SORT,
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

/** Writes only what differs from the defaults, so that an unfiltered list has a clean address. */
export function toSearchParams(filters: RoomFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q) {
    params.set('q', filters.q);
  }
  if (filters.branchId) {
    params.set('branchId', filters.branchId);
  }
  if (filters.minCapacity) {
    params.set('minCapacity', filters.minCapacity);
  }
  for (const key of [...filters.equipment].sort()) {
    params.append('equipment', key);
  }
  if (filters.date) {
    params.set('date', filters.date);
  }
  if (filters.from) {
    params.set('from', filters.from);
  }
  if (filters.to) {
    params.set('to', filters.to);
  }
  if (filters.sort !== DEFAULT_SORT) {
    params.set('sort', filters.sort);
  }
  if (filters.page > 0) {
    params.set('page', String(filters.page));
  }
  return params;
}

export function hasActiveFilters(filters: RoomFilters): boolean {
  return Boolean(
    filters.q ||
      filters.branchId ||
      filters.minCapacity ||
      filters.equipment.length > 0 ||
      filters.date ||
      filters.from ||
      filters.to,
  );
}

/** off: not asked; incomplete: only some of the three fields; invalid: the end is not after the start. */
export type AvailabilityState = 'off' | 'incomplete' | 'invalid' | 'ready';

export function availabilityOf(filters: Pick<RoomFilters, 'date' | 'from' | 'to'>): AvailabilityState {
  const filled = [filters.date, filters.from, filters.to].filter(Boolean).length;
  if (filled === 0) {
    return 'off';
  }
  if (filled < 3) {
    return 'incomplete';
  }
  return filters.to > filters.from ? 'ready' : 'invalid';
}

/** The call for the server; the free-room times are turned into UTC with the clocks of the organization. */
export function buildSearchParams(filters: RoomFilters, timeZone: string | null): RoomSearchParams {
  const params: RoomSearchParams = { page: filters.page, size: PAGE_SIZE, sort: filters.sort };
  const q = filters.q.trim();
  if (q) {
    params.q = q;
  }
  if (filters.branchId) {
    params.branchId = filters.branchId;
  }
  if (filters.minCapacity) {
    params.minCapacity = Number(filters.minCapacity);
  }
  if (filters.equipment.length > 0) {
    params.equipment = filters.equipment;
  }
  if (availabilityOf(filters) === 'ready' && timeZone) {
    params.availableFrom = zonedToUtc(filters.date, filters.from, timeZone).toISOString();
    params.availableTo = zonedToUtc(filters.date, filters.to, timeZone).toISOString();
  }
  return params;
}