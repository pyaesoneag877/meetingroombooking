import { http, HttpResponse } from 'msw';
import type { AuthUser } from '@/api/types/auth';
import { tokenStore } from '@/auth/token-store';
import { server } from './server';

export const owner: AuthUser = { id: 'u1', name: 'Aye Aye', email: 'aye@acme.test', role: 'OWNER', organizationId: 'o1' };
export const admin: AuthUser = { id: 'u3', name: 'Su Su', email: 'su@acme.test', role: 'ADMIN', organizationId: 'o1' };
export const staff: AuthUser = { id: 'u2', name: 'Kyaw Kyaw', email: 'kyaw@acme.test', role: 'STAFF', organizationId: 'o1' };

export function ok(data: unknown) {
  return HttpResponse.json({ success: true, message: 'OK', data, timestamp: '2030-01-01T00:00:00Z' });
}

export function failure(status: number, code: string, message: string, extra: object = {}) {
  return HttpResponse.json(
    { success: false, status, code, message, path: '/api/v1/x', fieldErrors: [], ...extra },
    { status },
  );
}

export function authResponse(user: AuthUser, accessToken: string, refreshToken: string) {
  return ok({ accessToken, refreshToken, tokenType: 'Bearer', expiresAt: '2030-01-01T00:00:00Z', user });
}

/** Pretends that the page was reloaded while this user had a valid session. */
export function restoreSessionOf(user: AuthUser) {
  tokenStore.setTokens({ accessToken: 'stale-access', refreshToken: 'stored-refresh' });
  tokenStore.setAccessToken(null); // a reload forgets the access token
  server.use(
    http.post('*/api/v1/auth/refresh', () => authResponse(user, 'fresh-access', 'fresh-refresh')),
    http.get('*/api/v1/auth/me', ({ request }) =>
      request.headers.get('Authorization') === 'Bearer fresh-access'
        ? ok(user)
        : failure(401, 'UNAUTHORIZED', 'Authentication is required or the token is invalid'),
    ),
  );
}