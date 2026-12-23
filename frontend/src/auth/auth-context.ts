import { createContext, useContext } from 'react';
import type { AuthUser, LoginRequest, RegisterOrganizationRequest } from '@/api/types/auth';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated' | 'unavailable';
/** expired: the server (or another tab) ended the session; signedOut: the user asked for it. */
export type SessionEndReason = 'expired' | 'signedOut';

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthUser | null;
  isAdmin: boolean;
  endReason: SessionEndReason | null;
  signIn: (credentials: LoginRequest) => Promise<void>;
  signUp: (details: RegisterOrganizationRequest) => Promise<void>;
  signOut: () => Promise<void>;
  /** Asks the server again after it could not be reached. */
  retry: () => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (!value) {
    throw new Error('useAuth must be used inside <AuthProvider>');
  }
  return value;
}