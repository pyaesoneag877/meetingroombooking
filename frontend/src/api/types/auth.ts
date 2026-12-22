export type Role = 'OWNER' | 'ADMIN' | 'STAFF' | 'CUSTOMER';
export type ResourceType = 'MEETING_ROOM' | 'CLINIC' | 'HOTEL';

export interface AuthUser {
  id: string;
  name: string;
  email: string;
  role: Role;
  organizationId: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresAt: string;
  user: AuthUser;
}

export interface LoginRequest {
  organizationSlug: string;
  email: string;
  password: string;
}

export interface RegisterOrganizationRequest {
  organizationName: string;
  slug: string;
  timeZone?: string;
  resourceType?: ResourceType;
  ownerName: string;
  email: string;
  password: string;
}