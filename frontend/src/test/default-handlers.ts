import { http, HttpResponse } from 'msw';

const emptyPage = { content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 };

function envelope(data: unknown) {
  return HttpResponse.json({ success: true, message: 'OK', data, timestamp: '2030-01-01T00:00:00Z' });
}

/** What the pretend backend answers unless a test says otherwise: an organization without any rooms. */
export const defaultHandlers = [
  http.get('*/api/v1/rooms', () => envelope(emptyPage)),
  http.get('*/api/v1/branches', () => envelope(emptyPage)),
  http.get('*/api/v1/organization', () =>
    envelope({
      id: 'o1',
      resourceType: 'MEETING_ROOM',
      organizationName: 'Acme',
      slug: 'acme-corp',
      timeZone: 'UTC',
      status: 'ACTIVE',
    }),
  ),
];