import { afterEach, describe, expect, it, vi } from 'vitest';
import { tokenStore } from './token-store';

afterEach(() => vi.restoreAllMocks());

describe('tokenStore', () => {
  it('keeps the access token in memory and the refresh token in storage', () => {
    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });

    expect(tokenStore.getAccessToken()).toBe('access');
    expect(tokenStore.getRefreshToken()).toBe('refresh');
    expect(localStorage.getItem('refresh-token')).toBe('refresh');
    // the short-lived token never touches storage
    expect(JSON.stringify(localStorage)).not.toContain('access"');
    expect(tokenStore.hasSession()).toBe(true);
  });

  it('forgets everything on clear and tells the subscribers', () => {
    const listener = vi.fn();
    const unsubscribe = tokenStore.subscribe(listener);
    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });

    tokenStore.clear();

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.getRefreshToken()).toBeNull();
    expect(tokenStore.hasSession()).toBe(false);
    expect(localStorage.getItem('refresh-token')).toBeNull();
    expect(listener).toHaveBeenCalledTimes(2);

    unsubscribe();
    tokenStore.setAccessToken('again');
    expect(listener).toHaveBeenCalledTimes(2);
  });

  it('only reports an ended session when the session was ended from outside', () => {
    const ended = vi.fn();
    const unsubscribe = tokenStore.onSessionEnded(ended);
    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });

    tokenStore.clear();
    expect(ended).not.toHaveBeenCalled();

    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });
    tokenStore.endSession();
    expect(ended).toHaveBeenCalledTimes(1);
    expect(tokenStore.hasSession()).toBe(false);

    unsubscribe();
    tokenStore.endSession();
    expect(ended).toHaveBeenCalledTimes(1);
  });

  it('keeps working when the browser refuses storage', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('denied');
    });
    vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(() => {
      throw new Error('denied');
    });

    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });
    expect(tokenStore.getRefreshToken()).toBe('refresh');
    expect(tokenStore.hasSession()).toBe(true);

    tokenStore.clear();
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('ends the session when another tab signs out', () => {
    const ended = vi.fn();
    const unsubscribe = tokenStore.onSessionEnded(ended);
    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });

    // what the other tab did
    localStorage.removeItem('refresh-token');
    window.dispatchEvent(new StorageEvent('storage', { key: 'refresh-token', oldValue: 'refresh', newValue: null }));

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(ended).toHaveBeenCalledTimes(1);
    unsubscribe();
  });

  it('ignores storage changes that are not about the session', () => {
    const ended = vi.fn();
    const unsubscribe = tokenStore.onSessionEnded(ended);
    tokenStore.setTokens({ accessToken: 'access', refreshToken: 'refresh' });

    window.dispatchEvent(new StorageEvent('storage', { key: 'theme', oldValue: 'dark', newValue: null }));
    // a rotated token in another tab is not a sign-out either
    window.dispatchEvent(new StorageEvent('storage', { key: 'refresh-token', oldValue: 'refresh', newValue: 'rotated' }));

    expect(tokenStore.getAccessToken()).toBe('access');
    expect(ended).not.toHaveBeenCalled();
    unsubscribe();
  });
});