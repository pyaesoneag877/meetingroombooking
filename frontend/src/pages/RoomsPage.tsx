import { Clock, DoorOpen, Search, SearchX, X } from 'lucide-react';
import { useCallback, useMemo, type ReactNode } from 'react';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { PageHeader } from '@/components/common/PageHeader';
import { Pagination } from '@/components/common/Pagination';
import { Button } from '@/components/ui/Button';
import { DebouncedInput } from '@/components/ui/DebouncedInput';
import { Field } from '@/components/ui/Field';
import { FilterChip } from '@/components/ui/FilterChip';
import { GlassCard } from '@/components/ui/GlassCard';
import { Input } from '@/components/ui/Input';
import { Select } from '@/components/ui/Select';
import { equipmentInfo, filterableIcons } from '@/features/rooms/equipment-icons';
import {
  availabilityOf,
  buildSearchParams,
  hasActiveFilters,
  SORT_OPTIONS,
  type RoomSort,
} from '@/features/rooms/filters';
import { useBranches, useOrganization, useRoomSearch } from '@/features/rooms/queries';
import { RoomCard } from '@/features/rooms/RoomCard';
import { RoomCardSkeleton } from '@/features/rooms/RoomCardSkeleton';
import { useRoomFilters } from '@/features/rooms/useRoomFilters';
import { cn } from '@/lib/cn';

const GRID = 'grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-3';

const digitsOnly = (value: string) => value.replace(/\D/g, '').replace(/^0+/, '').slice(0, 4);

export function RoomsPage() {
  const { filters, update, clear } = useRoomFilters();
  const availability = availabilityOf(filters);
  const filtersActive = hasActiveFilters(filters);

  // the clocks of the organization are only needed once somebody asks which rooms are free
  const organization = useOrganization(availability !== 'off');
  const timeZone = organization.data?.timeZone ?? null;
  const waitingForZone = availability === 'ready' && timeZone === null;

  const params = useMemo(() => buildSearchParams(filters, timeZone), [filters, timeZone]);
  const search = useRoomSearch(params, availability !== 'invalid' && !waitingForZone);
  const branches = useBranches();
  const data = search.data;

  const commitSearch = useCallback((q: string) => update({ q }, { replace: true }), [update]);
  const commitCapacity = useCallback((minCapacity: string) => update({ minCapacity }, { replace: true }), [update]);
  const toggleEquipment = (key: string) =>
    update({
      equipment: filters.equipment.includes(key)
        ? filters.equipment.filter((existing) => existing !== key)
        : [...filters.equipment, key],
    });
  const changePage = (page: number) => {
    update({ page });
    document.getElementById('room-results')?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  };

  const branchList = branches.data?.content ?? [];
  const branchKnown = branchList.some((branch) => branch.id === filters.branchId);

  let results: ReactNode;
  if (availability === 'invalid') {
    results = (
      <EmptyState
        icon={Clock}
        title="Check the time range"
        description="Choose an end time after the start time to see the rooms that are free."
      />
    );
  } else if (availability === 'ready' && organization.isError) {
    results = (
      <ErrorState
        message={organization.error?.message ?? 'Could not load the time zone of your organization.'}
        onRetry={() => void organization.refetch()}
      />
    );
  } else if (search.isError) {
    results = (
      <ErrorState message={search.error?.message ?? 'Could not load the rooms.'} onRetry={() => void search.refetch()} />
    );
  } else if (!data) {
    results = (
      <div role="status" aria-label="Loading rooms" className={GRID}>
        <span className="sr-only">Loading rooms…</span>
        {Array.from({ length: 6 }, (_, index) => (
          <RoomCardSkeleton key={index} />
        ))}
      </div>
    );
  } else if (data.content.length === 0) {
    results =
      data.totalElements > 0 ? (
        <EmptyState
          icon={SearchX}
          title="This page is empty"
          description="There are no rooms on this page any more."
          action={<Button onClick={() => update({ page: 0 })}>Back to the first page</Button>}
        />
      ) : (
        <EmptyState
          icon={filtersActive ? SearchX : DoorOpen}
          title="No rooms found"
          description={
            filtersActive
              ? 'No room matches these filters. Try removing some of them.'
              : 'There are no rooms yet. An administrator can add rooms in the administration section.'
          }
          action={
            filtersActive ? (
              <Button variant="glass" onClick={clear}>
                Show all rooms
              </Button>
            ) : undefined
          }
        />
      );
  } else {
    results = (
      <>
        <p className="mb-3 text-sm text-muted" aria-live="polite">
          {data.totalElements} {data.totalElements === 1 ? 'room' : 'rooms'} found
        </p>
        <ul className={GRID}>
          {data.content.map((room) => (
            <li key={room.id}>
              <RoomCard room={room} />
            </li>
          ))}
        </ul>
        <Pagination page={data.page} totalPages={data.totalPages} onPageChange={changePage} />
      </>
    );
  }

  return (
    <>
      <PageHeader title="Rooms" description="Find a room that fits your meeting, then see when it is free." />

      <GlassCard className="mb-6">
        <form role="search" aria-label="Room filters" onSubmit={(event) => event.preventDefault()} className="space-y-4">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <Field id="room-search" label="Search rooms" className="sm:col-span-2">
              <div className="relative">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted"
                  aria-hidden="true"
                />
                <DebouncedInput
                  id="room-search"
                  type="search"
                  value={filters.q}
                  onCommit={commitSearch}
                  placeholder="Name or location"
                  autoComplete="off"
                  className="pl-9"
                />
              </div>
            </Field>

            <Field id="room-branch" label="Branch">
              <Select
                id="room-branch"
                value={filters.branchId}
                onChange={(event) => update({ branchId: event.target.value })}
              >
                <option value="">All branches</option>
                {filters.branchId && !branchKnown && <option value={filters.branchId}>Selected branch</option>}
                {branchList.map((branch) => (
                  <option key={branch.id} value={branch.id}>
                    {branch.branchName}
                  </option>
                ))}
              </Select>
            </Field>

            <Field id="room-capacity" label="Minimum capacity">
              <DebouncedInput
                id="room-capacity"
                inputMode="numeric"
                value={filters.minCapacity}
                onCommit={commitCapacity}
                normalize={digitsOnly}
                placeholder="Any"
                autoComplete="off"
              />
            </Field>

            <Field id="room-date" label="Date">
              <Input
                id="room-date"
                type="date"
                value={filters.date}
                onChange={(event) => update({ date: event.target.value })}
              />
            </Field>

            <Field id="room-from" label="From">
              <Input
                id="room-from"
                type="time"
                value={filters.from}
                onChange={(event) => update({ from: event.target.value })}
              />
            </Field>

            <Field id="room-to" label="Until">
              <Input
                id="room-to"
                type="time"
                value={filters.to}
                onChange={(event) => update({ to: event.target.value })}
              />
            </Field>

            <Field id="room-sort" label="Sort by">
              <Select
                id="room-sort"
                value={filters.sort}
                onChange={(event) => update({ sort: event.target.value as RoomSort })}
              >
                {SORT_OPTIONS.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </Select>
            </Field>
          </div>

          {availability !== 'off' && (
            <div className="space-y-1">
              {availability === 'incomplete' && (
                <p className="text-sm text-muted">
                  Add a date, a start time and an end time to see only the rooms that are free.
                </p>
              )}
              {availability === 'invalid' && (
                <p role="alert" className="text-sm font-medium text-red-700 dark:text-red-300">
                  The end time must be after the start time.
                </p>
              )}
              {timeZone && <p className="text-xs text-muted">Times are in {timeZone}.</p>}
            </div>
          )}

          <fieldset>
            <legend className="mb-1.5 text-sm font-medium">Equipment</legend>
            <div className="flex flex-wrap gap-2">
              {filterableIcons.map((key) => {
                const { label, icon } = equipmentInfo(key);
                return (
                  <FilterChip
                    key={key}
                    selected={filters.equipment.includes(key)}
                    onToggle={() => toggleEquipment(key)}
                    icon={icon}
                  >
                    {label}
                  </FilterChip>
                );
              })}
            </div>
          </fieldset>

          {filtersActive && (
            <div className="flex justify-end">
              <Button variant="ghost" size="sm" onClick={clear}>
                <X className="size-4" aria-hidden="true" />
                Clear filters
              </Button>
            </div>
          )}
        </form>
      </GlassCard>

      <section
        id="room-results"
        aria-label="Search results"
        aria-busy={search.isFetching}
        className={cn('transition-opacity', search.isPlaceholderData && 'opacity-60')}
      >
        {results}
      </section>
    </>
  );
}