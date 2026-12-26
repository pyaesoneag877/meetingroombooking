import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import type { PageResponse } from '@/api/types/common';
import type { Branch, RoomSummary } from '@/api/types/room';
import { failure, ok, owner, restoreSessionOf } from '@/test/fixtures';
import { mockMatchMedia } from '@/test/matchMedia';
import { renderApp } from '@/test/renderApp';
import { server } from '@/test/server';

function room(overrides: Partial<RoomSummary> = {}): RoomSummary {
  return {
    id: 'r1',
    roomName: 'Boardroom A',
    branchId: 'b1',
    branchName: 'Head Office',
    location: 'Floor 2',
    capacity: 12,
    status: 'ACTIVE',
    primaryImageUrl: null,
    equipmentIcons: [],
    createdAt: '2030-01-01T00:00:00Z',
    ...overrides,
  };
}

function pageOf<T>(content: T[], extra: Partial<Omit<PageResponse<T>, 'content'>> = {}): PageResponse<T> {
  return {
    content,
    page: 0,
    size: 12,
    totalElements: content.length,
    totalPages: content.length > 0 ? 1 : 0,
    ...extra,
  };
}

const boardroom = room({
  id: 'r1',
  roomName: 'Boardroom A',
  equipmentIcons: ['projector', 'tv'],
  primaryImageUrl: 'https://img.test/a.jpg',
});
const huddle = room({ id: 'r2', roomName: 'Huddle 1', branchId: 'b2', branchName: 'Annex', location: null, capacity: 4 });

const branches: Branch[] = [
  { id: 'b1', branchName: 'Head Office', status: 'ACTIVE', createdAt: '2030-01-01T00:00:00Z' },
  { id: 'b2', branchName: 'Annex', status: 'ACTIVE', createdAt: '2030-01-01T00:00:00Z' },
];

const organization = {
  id: 'o1',
  resourceType: 'MEETING_ROOM',
  organizationName: 'Acme',
  slug: 'acme-corp',
};

/** A backend that has the two rooms; returns every address the rooms were asked for. */
function serveCatalog(
  rooms: (url: URL) => PageResponse<RoomSummary> = () => pageOf([boardroom, huddle]),
  timeZone = 'Asia/Yangon',
) {
  const requests: URL[] = [];
  server.use(
    http.get('*/api/v1/rooms', ({ request }) => {
      const url = new URL(request.url);
      requests.push(url);
      return ok(rooms(url));
    }),
    http.get('*/api/v1/branches', () => ok(pageOf(branches))),
    http.get('*/api/v1/organization', () => ok({ ...organization, timeZone, status: 'ACTIVE' })),
  );
  return requests;
}

// a field is only changed for good once the address bar has taken the new value
async function setField(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
  await waitFor(() => expect(screen.getByLabelText(label)).toHaveValue(value));
}

const lastRequest = (requests: URL[]) => requests[requests.length - 1];

beforeEach(() => {
  mockMatchMedia(true);
  restoreSessionOf(owner);
});

describe('RoomsPage', () => {
  it('lists the rooms with their details and links to each room', async () => {
    const requests = serveCatalog();
    renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'Boardroom A' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Huddle 1' })).toBeInTheDocument();
    expect(screen.getByText('12 people')).toBeInTheDocument();
    expect(screen.getByText('4 people')).toBeInTheDocument();
    expect(screen.getByText('Head Office · Floor 2')).toBeInTheDocument();
    expect(screen.getByText('2 rooms found')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Projector' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'TV' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Boardroom A' }).closest('a')).toHaveAttribute('href', '/rooms/r1');

    // the first call asks for the first page of twelve, by name, without any filter
    const first = requests[0].searchParams;
    expect(first.get('page')).toBe('0');
    expect(first.get('size')).toBe('12');
    expect(first.get('sort')).toBe('roomName,asc');
    expect(first.has('q')).toBe(false);
    expect(first.has('availableFrom')).toBe(false);

    // a picture that cannot be loaded gives way to the placeholder
    const photo = screen.getByAltText('Boardroom A');
    expect(photo).toHaveAttribute('src', 'https://img.test/a.jpg');
    fireEvent.error(photo);
    expect(screen.queryByAltText('Boardroom A')).not.toBeInTheDocument();
  });

  it('filters by branch and sorts, and keeps both in the address', async () => {
    const user = userEvent.setup();
    const requests = serveCatalog();
    const { router } = renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    await screen.findByRole('option', { name: 'Annex' });
    await user.selectOptions(screen.getByLabelText('Branch'), 'Annex');
    await waitFor(() => expect(lastRequest(requests).searchParams.get('branchId')).toBe('b2'));
    expect(router.state.location.search).toContain('branchId=b2');

    await user.selectOptions(screen.getByLabelText('Sort by'), 'Capacity (largest first)');
    await waitFor(() => expect(lastRequest(requests).searchParams.get('sort')).toBe('capacity,desc'));
    expect(lastRequest(requests).searchParams.get('branchId')).toBe('b2');
  });

  it('waits until the typing pauses before it searches', async () => {
    const user = userEvent.setup();
    const requests = serveCatalog();
    renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    await user.type(screen.getByLabelText('Search rooms'), 'hall');
    // nothing has been sent for h, ha, hal
    expect(requests).toHaveLength(1);

    await waitFor(() => expect(requests).toHaveLength(2));
    expect(requests.map((url) => url.searchParams.get('q'))).toEqual([null, 'hall']);
  });

  it('filters by equipment, and every chosen item has to be in the room', async () => {
    const user = userEvent.setup();
    const requests = serveCatalog();
    const { router } = renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    const projector = screen.getByRole('button', { name: 'Projector' });
    expect(projector).toHaveAttribute('aria-pressed', 'false');
    await user.click(projector);
    await waitFor(() => expect(projector).toHaveAttribute('aria-pressed', 'true'));
    await waitFor(() => expect(lastRequest(requests).searchParams.getAll('equipment')).toEqual(['projector']));

    await user.click(screen.getByRole('button', { name: 'Wi-Fi' }));
    await waitFor(() =>
      expect(lastRequest(requests).searchParams.getAll('equipment')).toEqual(['projector', 'wifi']),
    );
    expect(router.state.location.search).toContain('equipment=projector&equipment=wifi');

    await user.click(projector);
    await waitFor(() => expect(lastRequest(requests).searchParams.getAll('equipment')).toEqual(['wifi']));
  });

  it('asks for the free rooms with the clocks of the organization', async () => {
    const requests = serveCatalog();
    renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    await setField('Date', '2030-06-03');
    expect(
      await screen.findByText('Add a date, a start time and an end time to see only the rooms that are free.'),
    ).toBeInTheDocument();
    await setField('From', '09:00');
    await setField('Until', '10:00');

    // 09:00 in Yangon (UTC+6:30) is 02:30 UTC
    await waitFor(() =>
      expect(lastRequest(requests).searchParams.get('availableFrom')).toBe('2030-06-03T02:30:00.000Z'),
    );
    expect(lastRequest(requests).searchParams.get('availableTo')).toBe('2030-06-03T03:30:00.000Z');
    expect(await screen.findByText('Times are in Asia/Yangon.')).toBeInTheDocument();
    // while the three fields were not complete, no times were sent
    expect(requests.slice(0, -1).every((url) => !url.searchParams.has('availableFrom'))).toBe(true);
  });

  it('explains an end time that is not after the start, and does not search', async () => {
    const requests = serveCatalog();
    renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    await setField('Date', '2030-06-03');
    await setField('From', '10:00');
    await setField('Until', '09:00');

    expect(await screen.findByText('The end time must be after the start time.')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Check the time range' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Boardroom A' })).not.toBeInTheDocument();
    expect(requests.every((url) => !url.searchParams.has('availableFrom'))).toBe(true);
  });

  it('starts from the filters in the address and clears them all with one button', async () => {
    const user = userEvent.setup();
    const requests = serveCatalog();
    const { router } = renderApp('/rooms?minCapacity=8&equipment=tv&q=hall');
    await screen.findByRole('heading', { name: 'Boardroom A' });

    expect(screen.getByLabelText('Minimum capacity')).toHaveValue('8');
    expect(screen.getByLabelText('Search rooms')).toHaveValue('hall');
    expect(screen.getByRole('button', { name: 'TV' })).toHaveAttribute('aria-pressed', 'true');
    const first = requests[0].searchParams;
    expect(first.get('minCapacity')).toBe('8');
    expect(first.get('q')).toBe('hall');
    expect(first.getAll('equipment')).toEqual(['tv']);

    await user.click(screen.getByRole('button', { name: 'Clear filters' }));

    await waitFor(() => expect(router.state.location.search).toBe(''));
    expect(screen.getByLabelText('Search rooms')).toHaveValue('');
    expect(screen.getByLabelText('Minimum capacity')).toHaveValue('');
    expect(screen.getByRole('button', { name: 'TV' })).toHaveAttribute('aria-pressed', 'false');
    expect(screen.queryByRole('button', { name: 'Clear filters' })).not.toBeInTheDocument();
  });

  it('says so when no room matches, and offers all the rooms again', async () => {
    const user = userEvent.setup();
    serveCatalog(() => pageOf<RoomSummary>([]));
    const { router } = renderApp('/rooms?minCapacity=50');

    expect(await screen.findByRole('heading', { name: 'No rooms found' })).toBeInTheDocument();
    expect(screen.getByText('No room matches these filters. Try removing some of them.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Show all rooms' }));
    await waitFor(() => expect(router.state.location.search).toBe(''));
  });

  it('says so when there are no rooms at all', async () => {
    serveCatalog(() => pageOf<RoomSummary>([]));
    renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'No rooms found' })).toBeInTheDocument();
    expect(screen.getByText(/There are no rooms yet/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Show all rooms' })).not.toBeInTheDocument();
  });

  it('shows what went wrong and tries again on request', async () => {
    const user = userEvent.setup();
    let calls = 0;
    serveCatalog();
    server.use(
      http.get('*/api/v1/rooms', () => {
        calls += 1;
        return calls === 1 ? failure(500, 'INTERNAL_ERROR', 'boom') : ok(pageOf([boardroom]));
      }),
    );
    renderApp('/rooms');

    expect(await screen.findByRole('alert')).toHaveTextContent('boom');

    await user.click(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByRole('heading', { name: 'Boardroom A' })).toBeInTheDocument();
    expect(calls).toBe(2);
  });

  it('moves between pages and keeps the page in the address', async () => {
    const user = userEvent.setup();
    const requests = serveCatalog((url) => {
      const page = Number(url.searchParams.get('page') ?? '0');
      return pageOf([room({ id: `r${page}`, roomName: `Room page ${page}` })], {
        page,
        totalElements: 30,
        totalPages: 3,
      });
    });
    const { router } = renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'Room page 0' })).toBeInTheDocument();
    expect(screen.getByText('Page 1 of 3')).toBeInTheDocument();
    expect(screen.getByText('30 rooms found')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Next' }));

    expect(await screen.findByRole('heading', { name: 'Room page 1' })).toBeInTheDocument();
    expect(lastRequest(requests).searchParams.get('page')).toBe('1');
    expect(router.state.location.search).toBe('?page=1');
    expect(screen.getByText('Page 2 of 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeEnabled();
  });

  it('marks the rooms that are switched off, which only administrators get to see', async () => {
    serveCatalog(() => pageOf([room({ id: 'r9', roomName: 'Old Room', status: 'INACTIVE' })]));
    renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'Old Room' })).toBeInTheDocument();
    expect(screen.getByText('Inactive')).toBeInTheDocument();
  });

  it('shows placeholders while the rooms are loading', async () => {
    serveCatalog();
    server.use(
      http.get('*/api/v1/rooms', async () => {
        await delay(200);
        return ok(pageOf([boardroom]));
      }),
    );
    renderApp('/rooms');

    expect((await screen.findAllByTestId('room-skeleton')).length).toBeGreaterThan(0);
    expect(await screen.findByRole('heading', { name: 'Boardroom A' })).toBeInTheDocument();
    expect(screen.queryByTestId('room-skeleton')).not.toBeInTheDocument();
  });
});