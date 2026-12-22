import { request } from './http';
import type { AuthResponse, AuthUser, LoginRequest, RegisterOrganizationRequest } from './types/auth';

export const authApi = {
  login: (body: LoginRequest) => request<AuthResponse>('/auth/login', { method: 'POST', body, auth: false }),

  register: (body: RegisterOrganizationRequest) =>
    request<AuthResponse>('/auth/register', { method: 'POST', body, auth: false }),

  /** Revokes the refresh token on the server (this device only). */
  logout: (refreshToken: string) =>
    request<void>('/auth/logout', { method: 'POST', body: { refreshToken }, auth: false }),

  logoutEverywhere: () => request<void>('/auth/logout-all', { method: 'POST' }),

  me: () => request<AuthUser>('/auth/me'),
};