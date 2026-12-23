import { act, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { mockMatchMedia } from '@/test/matchMedia';
import { renderApp } from '@/test/renderApp';
import { server } from '@/test/server';
import { tokenStore } from './token-store';
import { admin, authResponse, failure, ok, owner, restoreSessionOf, staff } from '@/test/fixtures';

beforeEach(() => mockMatchMedia(true));

async function fillLogin(user: ReturnType<typeof userEvent.setup>, password = 'Secret123') {
  await user.type(screen.getByLabelText('Organization ID'), 'acme-corp');
  await user.type(screen.getByLabelText('Email'), 'aye@acme.test');
  await user.type(screen.getByLabelText('Password'), password);
  await user.click(screen.getByRole('button', { name: 'Sign in' }));
}

describe('signing in', () => {
  it('sends a visitor to the sign-in page and back to where they wanted to go', async () => {
    const user = userEvent.setup();
    const bodies: unknown[] = [];
    server.use(
      http.post('*/api/v1/auth/login', async ({ request }) => {
        bodies.push(await request.json());
        return authResponse(owner, 'access-1', 'refresh-1');
      }),
    );

    const { router } = renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    expect(router.state.location.search).toBe('?next=%2Frooms');

    await fillLogin(user);

    expect(await screen.findByRole('heading', { name: 'Rooms' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/rooms');
    expect(bodies).toEqual([{ organizationSlug: 'acme-corp', email: 'aye@acme.test', password: 'Secret123' }]);
    expect(tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(screen.getByText('Aye Aye')).toBeInTheDocument();
    expect(screen.getByText('Owner')).toBeInTheDocument();
    // the organization is remembered for the next visit
    expect(localStorage.getItem('last-organization')).toBe('acme-corp');
  });

  it('shows what the server says when the password is wrong', async () => {
    const user = userEvent.setup();
    server.use(http.post('*/api/v1/auth/login', () => failure(401, 'UNAUTHORIZED', 'Invalid credentials')));
    renderApp('/login');

    await fillLogin(user, 'WrongPass1');

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid credentials');
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('checks the form before asking the server', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      http.post('*/api/v1/auth/login', () => {
        calls += 1;
        return failure(401, 'UNAUTHORIZED', 'Invalid credentials');
      }),
    );
    renderApp('/login');

    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Enter your organization ID')).toBeInTheDocument();
    expect(screen.getByText('Enter your email')).toBeInTheDocument();
    expect(screen.getByText('Enter your password')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Email'), 'not-an-email');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Enter a valid email')).toBeInTheDocument();
    expect(calls).toBe(0);
  });

  it('puts the complaint of the server next to the field it is about', async () => {
    const user = userEvent.setup();
    server.use(
      http.post('*/api/v1/auth/login', () =>
        failure(400, 'VALIDATION_FAILED', 'Validation failed', {
          fieldErrors: [{ field: 'email', message: 'email is invalid' }],
        }),
      ),
    );
    renderApp('/login');

    await fillLogin(user);

    expect(await screen.findByText('email is invalid')).toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true');
  });

  it('does not show the sign-in page to somebody who is signed in', async () => {
    restoreSessionOf(owner);
    const { router } = renderApp('/login?next=/rooms');

    expect(await screen.findByRole('heading', { name: 'Rooms' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/rooms');
  });
});

describe('coming back after a reload', () => {
  it('renews the session with the stored refresh token and shows who is signed in', async () => {
    const bodies: unknown[] = [];
    restoreSessionOf(owner);
    server.use(
      http.post('*/api/v1/auth/refresh', async ({ request }) => {
        bodies.push(await request.json());
        return authResponse(owner, 'fresh-access', 'fresh-refresh');
      }),
    );

    renderApp('/');

    expect(screen.getByText('Loading your workspace…')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(screen.getByText('Aye Aye')).toBeInTheDocument();
    expect(bodies).toEqual([{ refreshToken: 'stored-refresh' }]);
    expect(tokenStore.getAccessToken()).toBe('fresh-access');
  });

  it('asks for a new sign-in when the server no longer accepts the session', async () => {
    tokenStore.setTokens({ accessToken: 'x', refreshToken: 'dead' });
    tokenStore.setAccessToken(null);
    server.use(
      http.post('*/api/v1/auth/refresh', () => failure(401, 'UNAUTHORIZED', 'Refresh token has already been used')),
    );

    renderApp('/rooms');

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Your session has ended');
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('keeps the session and offers to try again when the server cannot be reached', async () => {
    const user = userEvent.setup();
    let serverIsUp = false;
    tokenStore.setTokens({ accessToken: 'x', refreshToken: 'stored-refresh' });
    tokenStore.setAccessToken(null);
    server.use(
      http.post('*/api/v1/auth/refresh', () =>
        serverIsUp ? authResponse(owner, 'fresh-access', 'fresh-refresh') : failure(503, 'INTERNAL_ERROR', 'down'),
      ),
      http.get('*/api/v1/auth/me', () => ok(owner)),
    );

    renderApp('/');

    expect(await screen.findByRole('heading', { name: 'Server unavailable' })).toBeInTheDocument();
    expect(tokenStore.getRefreshToken()).toBe('stored-refresh');

    serverIsUp = true;
    await user.click(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
  });
});

describe('leaving', () => {
  it('signs out on the server and here, without a "session ended" notice', async () => {
    const user = userEvent.setup();
    const logoutBodies: unknown[] = [];
    restoreSessionOf(owner);
    server.use(
      http.post('*/api/v1/auth/logout', async ({ request }) => {
        logoutBodies.push(await request.json());
        return authResponse(owner, 'x', 'y');
      }),
    );
    const { router } = renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Rooms' });

    await user.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    expect(router.state.location.search).toBe('');
    expect(logoutBodies).toEqual([{ refreshToken: 'fresh-refresh' }]);
    expect(tokenStore.hasSession()).toBe(false);
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('takes the user to the sign-in page when the session ends while they work', async () => {
    restoreSessionOf(owner);
    renderApp('/rooms');
    await screen.findByRole('heading', { name: 'Rooms' });

    act(() => tokenStore.endSession());

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Your session has ended');
  });
});

describe('roles', () => {
  it('keeps staff out of the administration pages and hides their menu', async () => {
    restoreSessionOf(staff);
    renderApp('/admin/users');

    expect(await screen.findByRole('heading', { name: 'Access denied' })).toBeInTheDocument();
    expect(screen.queryByText('Administration')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Users' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Approvals' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Rooms' })).toBeInTheDocument();
    expect(screen.getByText('Staff')).toBeInTheDocument();
  });

  it('shows the administration pages and menu to administrators', async () => {
    restoreSessionOf(admin);
    renderApp('/admin/users');

    expect(await screen.findByRole('heading', { name: 'Users' })).toBeInTheDocument();
    expect(screen.getByText('Administration')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Approvals' })).toBeInTheDocument();
    expect(screen.getByText('Administrator')).toBeInTheDocument();
  });
});