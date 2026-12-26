import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { parseFilters, toSearchParams, type RoomFilters } from './filters';

export function useRoomFilters() {
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = useMemo(() => parseFilters(searchParams), [searchParams]);

  /** Changes some filters; the list goes back to its first page unless the page itself is what changes. */
  const update = useCallback(
    (patch: Partial<RoomFilters>, options: { replace?: boolean } = {}) => {
      setSearchParams(
        (current) => {
          const next: RoomFilters = { ...parseFilters(current), ...patch };
          if (!('page' in patch)) {
            next.page = 0;
          }
          return toSearchParams(next);
        },
        { replace: options.replace ?? false },
      );
    },
    [setSearchParams],
  );

  const clear = useCallback(() => setSearchParams(new URLSearchParams()), [setSearchParams]);

  return { filters, update, clear };
}