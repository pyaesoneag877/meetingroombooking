import type { Role } from '@/api/types/auth';

export function isAdminRole(role: Role | undefined): boolean {
  return role === 'OWNER' || role === 'ADMIN';
}

const labels: Record<Role, string> = {
  OWNER: 'Owner',
  ADMIN: 'Administrator',
  STAFF: 'Staff',
  CUSTOMER: 'Customer',
};

export function roleLabel(role: Role): string {
  return labels[role];
}