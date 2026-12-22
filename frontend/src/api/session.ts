import { tokenStore } from '@/auth/token-store';
import { ApiRequestError } from './errors';
import { sendRequest } from './http-core';
import type { AuthResponse } from './types/auth';

/** refreshed: new tokens; rejected: the server refused (the session is over); unavailable: try again later. */
export type RefreshOutcome = 'refreshed' | 'rejected' | 'unavailable';

const LOCK_NAME = 'roombook-token-refresh';

let inFlight: Promise<RefreshOutcome> | null = null;

/**
 * Renews the tokens. Calls that overlap share one renewal, and tabs of the same browser take turns,
 * because the backend treats a refresh token that is used twice as stolen and ends the whole session.
 */
export function refreshSession(): Promise<RefreshOutcome> {
  inFlight ??= withCrossTabLock(rotateTokens).finally(() => {
    inFlight = null;
  });
  return inFlight;
}

function withCrossTabLock<T>(task: () => Promise<T>): Promise<T> {
  if (typeof navigator !== 'undefined' && 'locks' in navigator) {
    return navigator.locks.request(LOCK_NAME, task);
  }
  return task();
}

async function rotateTokens(): Promise<RefreshOutcome> {
  // read inside the lock: another tab may have rotated the token while this one was waiting
  const refreshToken = tokenStore.getRefreshToken();
  if (!refreshToken) {
    tokenStore.endSession();
    return 'rejected';
  }
  try {
    const auth = await sendRequest<AuthResponse>(
      '/auth/refresh',
      { method: 'POST', body: { refreshToken }, auth: false },
      null,
    );
    tokenStore.setTokens({ accessToken: auth.accessToken, refreshToken: auth.refreshToken });
    return 'refreshed';
  } catch (error) {
    const refused =
      error instanceof ApiRequestError && error.status >= 400 && error.status < 500 && error.status !== 429;
    if (refused) {
      tokenStore.endSession();
      return 'rejected';
    }
    // the server is down or busy: the session is not over, it is just not renewable right now
    return 'unavailable';
  }
}