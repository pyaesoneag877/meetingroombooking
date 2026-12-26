import type { ResourceType } from './auth';
import type { Status } from './common';

export interface RoomSummary {
  id: string;
  roomName: string;
  branchId: string;
  branchName: string;
  location: string | null;
  capacity: number;
  status: Status;
  primaryImageUrl: string | null;
  equipmentIcons: string[];
  createdAt: string;
}

export interface Branch {
  id: string;
  branchName: string;
  status: Status;
  createdAt: string;
}

export interface Organization {
  id: string;
  resourceType: ResourceType;
  organizationName: string;
  slug: string;
  timeZone: string;
  status: Status;
}