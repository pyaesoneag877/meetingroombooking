import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { mockMatchMedia } from '@/test/matchMedia';
import { ThemeProvider } from '@/theme/ThemeProvider';
import { AppLayout } from './AppLayout';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/auth/AuthProvider';

function renderLayout() {
  const router = createMemoryRouter([
    {
      path: '/',
      element: <AppLayout />,
      children: [
        { index: true, element: <p>Dashboard content</p>, handle: { title: 'Dashboard' } },
        { path: 'rooms', element: <p>Rooms content</p>, handle: { title: 'Rooms' } },
      ],
    },
  ]);
    return render(
      <QueryClientProvider client={new QueryClient()}>
        <ThemeProvider>
          <AuthProvider>
            <RouterProvider router={router} />
          </AuthProvider>
        </ThemeProvider>
      </QueryClientProvider>,
    );
}

const sidebar = () => document.getElementById('app-sidebar') as HTMLElement;
const page = () => screen.getByTestId('page');
const toggle = () => document.querySelector('[aria-controls="app-sidebar"]') as HTMLElement;

describe('AppLayout on a phone', () => {
  beforeEach(() => mockMatchMedia(false));

  it('starts with the drawer closed and the page in place', () => {
    renderLayout();

    expect(sidebar()).toHaveAttribute('inert');
    expect(page()).not.toHaveAttribute('inert');
    expect(toggle()).toHaveAttribute('aria-expanded', 'false');
    expect(page().className).not.toContain('max-lg:translate-x-(--drawer-w)');
  });

  it('opens the drawer and pushes the page aside', async () => {
    const user = userEvent.setup();
    renderLayout();

    await user.click(toggle());

    expect(sidebar()).not.toHaveAttribute('inert');
    expect(toggle()).toHaveAttribute('aria-expanded', 'true');
    expect(page().className).toContain('max-lg:translate-x-(--drawer-w)');
    // the page behind the drawer cannot be reached, and it does not scroll
    expect(page()).toHaveAttribute('inert');
    expect(document.body.style.overflow).toBe('hidden');
  });

  it('closes with Escape, the close button and a tap on the page that stayed visible', async () => {
    const user = userEvent.setup();
    renderLayout();

    await user.click(toggle());
    await user.keyboard('{Escape}');
    expect(sidebar()).toHaveAttribute('inert');
    expect(document.body.style.overflow).toBe('');

    await user.click(toggle());
    await user.click(screen.getByRole('button', { name: 'Close navigation menu' }));
    expect(sidebar()).toHaveAttribute('inert');

    await user.click(toggle());
    await user.click(screen.getByTestId('drawer-overlay'));
    expect(sidebar()).toHaveAttribute('inert');
    expect(page()).not.toHaveAttribute('inert');
  });

  it('puts the page back in front after choosing a destination', async () => {
    const user = userEvent.setup();
    renderLayout();

    await user.click(toggle());
    await user.click(screen.getByRole('link', { name: 'Rooms' }));

    expect(screen.getByText('Rooms content')).toBeInTheDocument();
    expect(screen.getByTestId('topbar-title')).toHaveTextContent('Rooms');
    expect(sidebar()).toHaveAttribute('inert');
  });
});

describe('AppLayout on a desktop', () => {
  beforeEach(() => mockMatchMedia(true));

  it('starts with the sidebar open and the page making room for it', () => {
    renderLayout();

    expect(sidebar()).not.toHaveAttribute('inert');
    expect(page().className).toContain('lg:ml-(--drawer-w)');
    // there is no overlay to dismiss and the page is never blocked on a desktop
    expect(page()).not.toHaveAttribute('inert');
  });

  it('closes and reopens, and remembers the choice', async () => {
    const user = userEvent.setup();
    renderLayout();

    await user.click(toggle());
    expect(sidebar()).toHaveAttribute('inert');
    expect(page().className).not.toContain('lg:ml-(--drawer-w)');
    expect(localStorage.getItem('sidebar-open')).toBe('false');

    await user.click(toggle());
    expect(sidebar()).not.toHaveAttribute('inert');
    expect(localStorage.getItem('sidebar-open')).toBe('true');
  });

  it('starts closed when it was closed last time', () => {
    localStorage.setItem('sidebar-open', 'false');
    renderLayout();

    expect(sidebar()).toHaveAttribute('inert');
  });

  it('keeps the drawer open when a destination is chosen', async () => {
    const user = userEvent.setup();
    renderLayout();

    await user.click(screen.getByRole('link', { name: 'Rooms' }));

    expect(screen.getByText('Rooms content')).toBeInTheDocument();
    expect(sidebar()).not.toHaveAttribute('inert');
  });
});

describe('theme and title', () => {
  beforeEach(() => mockMatchMedia(true));

  it('switches between the light and the dark theme and remembers it', async () => {
    const user = userEvent.setup();
    renderLayout();
    expect(document.documentElement).not.toHaveClass('dark');

    await user.click(screen.getByRole('button', { name: 'Switch to dark theme' }));
    expect(document.documentElement).toHaveClass('dark');
    expect(localStorage.getItem('theme')).toBe('dark');

    await user.click(screen.getByRole('button', { name: 'Switch to light theme' }));
    expect(document.documentElement).not.toHaveClass('dark');
    expect(localStorage.getItem('theme')).toBe('light');
  });

  it('starts in the theme that was chosen last time', () => {
    localStorage.setItem('theme', 'dark');
    renderLayout();

    expect(document.documentElement).toHaveClass('dark');
  });

  it('shows the title of the current page in the top bar and the tab', async () => {
    const user = userEvent.setup();
    renderLayout();
    expect(screen.getByTestId('topbar-title')).toHaveTextContent('Dashboard');
    expect(document.title).toBe('Dashboard · RoomBook');

    await user.click(screen.getByRole('link', { name: 'Rooms' }));

    expect(screen.getByTestId('topbar-title')).toHaveTextContent('Rooms');
    expect(document.title).toBe('Rooms · RoomBook');
  });
});