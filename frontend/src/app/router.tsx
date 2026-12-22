import { createBrowserRouter, type RouteObject } from 'react-router-dom';
import { AppLayout } from '@/components/layout/AppLayout';
import { DashboardPage } from '@/pages/DashboardPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { PlaceholderPage } from '@/pages/PlaceholderPage';
import { PublicPlaceholderPage } from '@/pages/PublicPlaceholderPage';

// development only: a screen to try the API layer; it is left out of the production build
const devRoutes: RouteObject[] = import.meta.env.DEV
  ? [
      {
        path: 'dev/api',
        lazy: async () => {
          const { DevApiPage } = await import('@/pages/dev/DevApiPage');
          return { Component: DevApiPage };
        },
        handle: { title: 'API playground' },
      },
    ]
  : [];

export const router = createBrowserRouter([
  {
    path: '/',
    element: <AppLayout />,
    children: [
      { index: true, element: <DashboardPage />, handle: { title: 'Dashboard' } },
      {
        path: 'rooms',
        element: <PlaceholderPage title="Rooms" description="Find a room that fits your meeting." day="Day 32-33" />,
        handle: { title: 'Rooms' },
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
        path: 'admin/bookings',
        element: <PlaceholderPage title="Approvals" description="Confirm or reject pending bookings." day="Day 40-41" />,
        handle: { title: 'Approvals' },
      },
      {
        path: 'admin/branches',
        element: <PlaceholderPage title="Branches & rooms" description="Manage branches, rooms and equipment." day="Day 42-43" />,
        handle: { title: 'Branches & rooms' },
      },
      {
        path: 'admin/users',
        element: <PlaceholderPage title="Users" description="Manage the people of your organization." day="Day 44" />,
        handle: { title: 'Users' },
      },
      {
        path: 'settings',
        element: <PlaceholderPage title="Settings" description="Your account and organization settings." day="Day 45" />,
        handle: { title: 'Settings' },
      },
      ...devRoutes,
      { path: '*', element: <NotFoundPage />, handle: { title: 'Page not found' } },
    ],
  },
  {
    path: '/login',
    element: <PublicPlaceholderPage title="Sign in" description="The sign-in form is built on Day 31." />,
  },
  {
    path: '/register',
    element: <PublicPlaceholderPage title="Create your organization" description="Registration is built on Day 31." />,
  },
  {
    path: '/rsvp/:token',
    element: <PublicPlaceholderPage title="Your invitation" description="Guests answer their invitation here (Day 41)." />,
  },
]);