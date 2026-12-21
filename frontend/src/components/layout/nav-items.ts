import {
  Bell,
  Building2,
  CalendarCheck,
  CalendarDays,
  ClipboardCheck,
  DoorOpen,
  LayoutDashboard,
  Settings,
  Users,
  type LucideIcon,
} from 'lucide-react';

export interface NavItem {
  to: string;
  label: string;
  icon: LucideIcon;
  end?: boolean;
}

export interface NavSection {
  title?: string;
  /** Shown to admins only once the login (Day 31) is connected. */
  admin?: boolean;
  items: NavItem[];
}

export const navSections: NavSection[] = [
  {
    items: [
      { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
      { to: '/rooms', label: 'Rooms', icon: DoorOpen },
      { to: '/calendar', label: 'Calendar', icon: CalendarDays },
      { to: '/bookings', label: 'My bookings', icon: CalendarCheck },
      { to: '/notifications', label: 'Notifications', icon: Bell },
    ],
  },
  {
    title: 'Administration',
    admin: true,
    items: [
      { to: '/admin/bookings', label: 'Approvals', icon: ClipboardCheck },
      { to: '/admin/branches', label: 'Branches & rooms', icon: Building2 },
      { to: '/admin/users', label: 'Users', icon: Users },
      { to: '/settings', label: 'Settings', icon: Settings },
    ],
  },
];