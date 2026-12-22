import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { tokenStore } from '@/auth/token-store';
import { server } from '@/test/server';
import { ApiRequestError } from './errors';
import { request } from './http';

const user = { id: 'u1', name: 'Aye', email: 'aye@acme.test', role: 'OWNER', organizationId: 'o1' };

function ok(data: unknown) {
  return HttpResponse.json({ success: true, message: 'OK', data, timestamp: '2030-01-01T00:00:00Z' });
}

function failure(status: number, code: string, message: string, extra: object = {}) {
  return HttpResponse.json(
    { success: false, status, code, message, path: '/api/v1/x', fieldErrors: [], ...extra },
    { status },
  );
}

const unauthorized = () => failure(401, 'UNAUTHORIZED', 'Authentication is required or the token is invalid');

function authResponse(access: string, refresh: string) {
  return ok({
    accessToken: access,
    refreshToken: refresh,
    tokenType: 'Bearer',
    expiresAt: '2030-01-01T00:00:00Z',
    user,
  });
}

describe('request: building the call and reading the answer', () => {
  it('sends the access token, builds the query and unwraps the data', async () => {
    tokenStore.setTokens({ accessToken: 'abc', refreshToken: 'r1' });
    const seen: string[] = [];
    server.use(
      http.get('*/api/v1/rooms', ({ request: req }) => {
        seen.push(req.headers.get('Authorization') ?? 'none', new URL(req.url).search);
        return ok({ hello: 'world' });
      }),
    );

    const data = await request<{ hello: string }>('/rooms', {
      query: { q: 'big room', status: ['ACTIVE', 'INACTIVE'], page: 0, flag: true, empty: '', none: undefined, nil: null },
    });

    expect(data).toEqual({ hello: 'world' });
    expect(seen).toEqual(['Bearer abc', '?q=big+room&status=ACTIVE&status=INACTIVE&page=0&flag=true']);
  });

  it('sends a JSON body with its content type', async () => {
    const seen: unknown[] = [];
    server.use(
      http.post('*/api/v1/things', async ({ request: req }) => {
        seen.push(req.headers.get('Content-Type'), await req.json());
        return ok({ id: 1 });
      }),
    );

    await request('/things', { method: 'POST', body: { name: 'Room A' } });

    expect(seen).toEqual(['application/json', { name: 'Room A' }]);
  });

  it('returns nothing for an answer without data', async () => {
    server.use(
      http.post('*/api/v1/auth/logout', () =>
        HttpResponse.json({ success: true, message: 'Logged out', data: null, timestamp: 'now' }),
      ),
    );

    await expect(request('/auth/logout', { method: 'POST', auth: false })).resolves.toBeUndefined();
  });

  it('turns a validation answer into an ApiRequestError with its field errors', async () => {
    server.use(
      http.post('*/api/v1/users', () =>
        failure(400, 'VALIDATION_FAILED', 'Validation failed', {
          fieldErrors: [{ field: 'email', message: 'email is invalid' }],
        }),
      ),
    );

    const error = await request('/users', { method: 'POST', body: {} }).catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiRequestError);
    expect(error).toMatchObject({ status: 400, code: 'VALIDATION_FAILED', message: 'Validation failed' });
    expect((error as ApiRequestError).fieldMessage('email')).toBe('email is invalid');
    expect((error as ApiRequestError).fieldMessage('name')).toBeUndefined();
  });

  it('turns an answer that is not ours into a readable error', async () => {
    server.use(http.get('*/api/v1/rooms', () => new HttpResponse('Bad Gateway', { status: 502 })));

    await expect(request('/rooms')).rejects.toMatchObject({
      status: 502,
      code: 'HTTP_502',
      message: 'The server had a problem. Please try again in a moment.',
    });
  });

  it('turns a lost connection into a network error', async () => {
    server.use(http.get('*/api/v1/rooms', () => HttpResponse.error()));

    const error = await request('/rooms').catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiRequestError);
    expect(error).toMatchObject({ status: 0, code: 'NETWORK_ERROR' });
    expect((error as ApiRequestError).isNetworkError).toBe(true);
  });
});

describe('request: the access token has expired', () => {
  it('renews the session and repeats the call without the caller noticing', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    const refreshBodies: unknown[] = [];
    server.use(
      http.get('*/api/v1/auth/me', ({ request: req }) =>
        req.headers.get('Authorization') === 'Bearer new-access' ? ok(user) : unauthorized(),
      ),
      http.post('*/api/v1/auth/refresh', async ({ request: req }) => {
        refreshBodies.push(await req.json());
        return authResponse('new-access', 'r2');
      }),
    );

    await expect(request('/auth/me')).resolves.toEqual(user);

    expect(refreshBodies).toEqual([{ refreshToken: 'r1' }]);
    expect(tokenStore.getAccessToken()).toBe('new-access');
    expect(tokenStore.getRefreshToken()).toBe('r2');
  });

  it('renews only once when several calls expire together', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    let refreshCalls = 0;
    server.use(
      http.get('*/api/v1/auth/me', ({ request: req }) =>
        req.headers.get('Authorization') === 'Bearer new-access' ? ok(user) : unauthorized(),
      ),
      http.post('*/api/v1/auth/refresh', async () => {
        refreshCalls += 1;
        await delay(30);
        return authResponse('new-access', 'r2');
      }),
    );

    const results = await Promise.all(Array.from({ length: 5 }, () => request('/auth/me')));

    expect(results).toHaveLength(5);
    expect(refreshCalls).toBe(1);
  });

  it('uses the new token directly when another call has already renewed it', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    let refreshCalls = 0;
    server.use(
      http.get('*/api/v1/auth/me', ({ request: req }) => {
        if (req.headers.get('Authorization') === 'Bearer old-access') {
          // meanwhile somebody else renewed the tokens
          tokenStore.setTokens({ accessToken: 'new-access', refreshToken: 'r2' });
          return unauthorized();
        }
        return ok(user);
      }),
      http.post('*/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return authResponse('x', 'y');
      }),
    );

    await expect(request('/auth/me')).resolves.toEqual(user);
    expect(refreshCalls).toBe(0);
  });

  it('renews with the newest refresh token, which another tab may have rotated', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    const refreshBodies: unknown[] = [];
    server.use(
      http.get('*/api/v1/auth/me', ({ request: req }) => {
        if (req.headers.get('Authorization') === 'Bearer old-access') {
          localStorage.setItem('refresh-token', 'r-from-other-tab');
          return unauthorized();
        }
        return ok(user);
      }),
      http.post('*/api/v1/auth/refresh', async ({ request: req }) => {
        refreshBodies.push(await req.json());
        return authResponse('new-access', 'r3');
      }),
    );

    await request('/auth/me');

    expect(refreshBodies).toEqual([{ refreshToken: 'r-from-other-tab' }]);
    expect(tokenStore.getRefreshToken()).toBe('r3');
  });

  it('ends the session when the server refuses to renew it', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    const ended = vi.fn();
    tokenStore.onSessionEnded(ended);
    let refreshCalls = 0;
    server.use(
      http.get('*/api/v1/auth/me', () => unauthorized()),
      http.post('*/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return failure(401, 'UNAUTHORIZED', 'Refresh token has already been used');
      }),
    );

    await expect(request('/auth/me')).rejects.toMatchObject({ status: 401, code: 'UNAUTHORIZED' });

    expect(refreshCalls).toBe(1);
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.hasSession()).toBe(false);
    expect(ended).toHaveBeenCalledTimes(1);
  });

  it('keeps the session when the server cannot be asked right now', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    const ended = vi.fn();
    tokenStore.onSessionEnded(ended);
    server.use(
      http.get('*/api/v1/auth/me', () => unauthorized()),
      http.post('*/api/v1/auth/refresh', () => failure(503, 'INTERNAL_ERROR', 'down')),
    );

    await expect(request('/auth/me')).rejects.toMatchObject({ status: 401 });

    expect(tokenStore.hasSession()).toBe(true);
    expect(tokenStore.getRefreshToken()).toBe('r1');
    expect(ended).not.toHaveBeenCalled();
  });

  it('does not loop when the repeated call is refused too', async () => {
    tokenStore.setTokens({ accessToken: 'old-access', refreshToken: 'r1' });
    let refreshCalls = 0;
    server.use(
      http.get('*/api/v1/auth/me', () => unauthorized()),
      http.post('*/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return authResponse('new-access', 'r2');
      }),
    );

    await expect(request('/auth/me')).rejects.toMatchObject({ status: 401 });

    expect(refreshCalls).toBe(1);
    expect(tokenStore.getAccessToken()).toBe('new-access');
  });

  it('does not try to renew anything for somebody who never signed in', async () => {
    let refreshCalls = 0;
    server.use(
      http.get('*/api/v1/auth/me', () => unauthorized()),
      http.post('*/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return authResponse('x', 'y');
      }),
    );

    await expect(request('/auth/me')).rejects.toMatchObject({ status: 401 });
    expect(refreshCalls).toBe(0);
  });

  it('sends no token and never renews for calls that are public', async () => {
    tokenStore.setTokens({ accessToken: 'abc', refreshToken: 'r1' });
    const seen: string[] = [];
    let refreshCalls = 0;
    server.use(
      http.post('*/api/v1/auth/login', ({ request: req }) => {
        seen.push(req.headers.get('Authorization') ?? 'none');
        return failure(401, 'UNAUTHORIZED', 'Invalid credentials');
      }),
      http.post('*/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return authResponse('x', 'y');
      }),
    );

    await expect(
      request('/auth/login', { method: 'POST', body: {}, auth: false }),
    ).rejects.toMatchObject({ status: 401, message: 'Invalid credentials' });

    expect(seen).toEqual(['none']);
    expect(refreshCalls).toBe(0);
    expect(tokenStore.hasSession()).toBe(true);
  });
});