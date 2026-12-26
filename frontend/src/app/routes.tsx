import type { RouteObject } from 'react-router-dom';
import { GuestOnly, RequireAdmin, RequireAuth } from '@/auth/guards';
import { AppLayout } from '@/components/layout/AppLayout';
import { DashboardPage } from '@/pages/DashboardPage';
import { LoginPage } from '@/pages/LoginPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { PlaceholderPage } from '@/pages/PlaceholderPage';
import { PublicPlaceholderPage } from '@/pages/PublicPlaceholderPage';
import { RoomsPage } from '@/pages/RoomsPage';

export const routes: RouteObject[] = [
  {
    element: <RequireAuth />,
    children: [
      {
        path: '/',
        element: <AppLayout />,
        children: [
          { index: true, element: <DashboardPage />, handle: { title: 'Dashboard' } },
          { path: 'rooms', element: <RoomsPage />, handle: { title: 'Rooms' } },
          {
            path: 'rooms/:roomId',
            element: (
              <PlaceholderPage title="Room details" description="Everything about one room, and its calendar." day="Day 33" />
            ),
            handle: { title: 'Room details' },
          },
          {
            path: 'calendar',
            element: <PlaceholderPage title="Calendar" description="See every booking on a calendar." day="Day 34-35" />,
            handle: { title: 'Calendar' },
          },
          {
            path: 'bookings',
            element: <PlaceholderPage title="My bookings" description="Your upcoming and past bookings." day="Day 36-38" />,
            handle: { title: 'My bookings' },
          },
          {
            path: 'notifications',
            element: <PlaceholderPage title="Notifications" description="What happened to your bookings." day="Day 39" />,
            handle: { title: 'Notifications' },
          },
          {
            path: 'settings',
            element: <PlaceholderPage title="Settings" description="Your account and organization settings." day="Day 45" />,
            handle: { title: 'Settings' },
          },
          {
            element: <RequireAdmin />,
            children: [
              {
                path: 'admin/bookings',
                element: <PlaceholderPage title="Approvals" description="Confirm or reject pending bookings." day="Day 40-41" />,
                handle: { title: 'Approvals' },
              },
              {
                path: 'admin/branches',
                element: (
                  <PlaceholderPage title="Branches & rooms" description="Manage branches, rooms and equipment." day="Day 42-43" />
                ),
                handle: { title: 'Branches & rooms' },
              },
              {
                path: 'admin/users',
                element: <PlaceholderPage title="Users" description="Manage the people of your organization." day="Day 44" />,
                handle: { title: 'Users' },
              },
            ],
          },
          { path: '*', element: <NotFoundPage />, handle: { title: 'Page not found' } },
        ],
      },
    ],
  },
  {
    element: <GuestOnly />,
    children: [
      { path: '/login', element: <LoginPage /> },
    ],
  },
  {
    path: '/rsvp/:token',
    element: <PublicPlaceholderPage title="Your invitation" description="Guests answer their invitation here (Day 41)." />,
  },
];