import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { authApi } from '@/api/auth';
import { ApiRequestError } from '@/api/errors';
import { refreshSession } from '@/api/session';
import type { AuthUser, LoginRequest, RegisterOrganizationRequest } from '@/api/types/auth';
import { AuthContext, type AuthContextValue, type AuthStatus, type SessionEndReason } from './auth-context';
import { isAdminRole } from './roles';
import { tokenStore } from './token-store';

interface AuthState {
  status: AuthStatus;
  user: AuthUser | null;
}

const SIGNED_OUT: AuthState = { status: 'unauthenticated', user: null };

/** After a reload the access token is gone: renew it with the refresh token, then ask who we are. */
async function restoreSession(): Promise<AuthState> {
  const outcome = await refreshSession();
  if (outcome === 'rejected') {
    return SIGNED_OUT;
  }
  if (outcome === 'unavailable') {
    return { status: 'unavailable', user: null };
  }
  try {
    return { status: 'authenticated', user: await authApi.me() };
  } catch (error) {
    const unreachable = error instanceof ApiRequestError && (error.status === 0 || error.status >= 500);
    return unreachable ? { status: 'unavailable', user: null } : SIGNED_OUT;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [state, setState] = useState<AuthState>(() =>
    tokenStore.hasSession() ? { status: 'loading', user: null } : SIGNED_OUT,
  );
  const [endReason, setEndReason] = useState<SessionEndReason | null>(null);
  const loading = state.status === 'loading';

  useEffect(() => {
    if (!loading) {
      return;
    }
    let cancelled = false;
    void restoreSession().then((next) => {
      if (!cancelled) {
        setState(next);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [loading]);

  // the server (or another tab) ended the session while the application was open
  useEffect(
    () =>
      tokenStore.onSessionEnded(() => {
        setState(SIGNED_OUT);
        setEndReason('expired');
      }),
    [],
  );

  const signIn = useCallback(
    async (credentials: LoginRequest) => {
      const auth = await authApi.login(credentials);
      tokenStore.setTokens({ accessToken: auth.accessToken, refreshToken: auth.refreshToken });
      queryClient.clear();
      setEndReason(null);
      setState({ status: 'authenticated', user: auth.user });
    },
    [queryClient],
  );

  const signUp = useCallback(
    async (details: RegisterOrganizationRequest) => {
      const auth = await authApi.register(details);
      tokenStore.setTokens({ accessToken: auth.accessToken, refreshToken: auth.refreshToken });
      queryClient.clear();
      setEndReason(null);
      setState({ status: 'authenticated', user: auth.user });
    },
    [queryClient],
  );

  const signOut = useCallback(async () => {
    const refreshToken = tokenStore.getRefreshToken();
    if (refreshToken) {
      try {
        await authApi.logout(refreshToken);
      } catch {
        /* the server may be unreachable: this device is signed out all the same */
      }
    }
    tokenStore.clear();
    queryClient.clear();
    setEndReason('signedOut');
    setState(SIGNED_OUT);
  }, [queryClient]);

  const retry = useCallback(() => setState({ status: 'loading', user: null }), []);

  const value = useMemo<AuthContextValue>(
    () => ({
      status: state.status,
      user: state.user,
      isAdmin: isAdminRole(state.user?.role),
      endReason,
      signIn,
      signUp,
      signOut,
      retry,
    }),
    [state, endReason, signIn, signUp, signOut, retry],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}