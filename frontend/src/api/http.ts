import { tokenStore } from '@/auth/token-store';
import { ApiRequestError } from './errors';
import { sendRequest, type RequestOptions } from './http-core';
import { refreshSession } from './session';

export type { RequestOptions, QueryValue } from './http-core';

/**
 * The call every feature uses. When the access token has expired (401) it renews the session once
 * and repeats the call, so that the user never notices.
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const useAuth = options.auth !== false;
  const usedToken = useAuth ? tokenStore.getAccessToken() : null;
  try {
    return await sendRequest<T>(path, options, usedToken);
  } catch (error) {
    if (!useAuth || !(error instanceof ApiRequestError) || error.status !== 401 || !tokenStore.hasSession()) {
      throw error;
    }

    const current = tokenStore.getAccessToken();
    if (current && current !== usedToken) {
      // another call renewed the tokens while this one was on its way: just use the new one
      return sendRequest<T>(path, options, current);
    }

    const outcome = await refreshSession();
    if (outcome !== 'refreshed') {
      throw error;
    }
    // one repeat only: a second 401 is an answer, not a reason to loop
    return sendRequest<T>(path, options, tokenStore.getAccessToken());
  }
}