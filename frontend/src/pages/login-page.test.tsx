import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { mockMatchMedia } from '@/test/matchMedia';
import { renderApp } from '@/test/renderApp';

beforeEach(() => {
  localStorage.clear();
  mockMatchMedia(false);
});

afterEach(() => {
  localStorage.clear();
});

describe('LoginPage', () => {
  it('starts in the organization field on a first visit', async () => {
    renderApp('/login');

    const orgInput = screen.getByLabelText('Organization ID');
    await waitFor(() => expect(orgInput).toHaveFocus());
    expect(orgInput).toHaveValue('');
  });

  it('puts the cursor in the email field when the organization is remembered', async () => {
    localStorage.setItem('last-organization', 'acme-corp');
    renderApp('/login');

    expect(screen.getByLabelText('Organization ID')).toHaveValue('acme-corp');
    await waitFor(() => expect(screen.getByLabelText('Email')).toHaveFocus());
  });

  it('skips autofocus on coarse-pointer devices', () => {
    mockMatchMedia(true);
    renderApp('/login');

    expect(screen.getByLabelText('Organization ID')).not.toHaveFocus();
    expect(screen.getByLabelText('Email')).not.toHaveFocus();
  });

  it('warns while Caps Lock is on and stops warning when it is off or the field is left', () => {
    renderApp('/login');
    const password = screen.getByLabelText('Password');

    fireEvent.keyUp(password, { key: 'A', modifierCapsLock: true });
    expect(screen.getByText('Caps Lock is on')).toBeInTheDocument();

    fireEvent.keyUp(password, { key: 'a', modifierCapsLock: false });
    expect(screen.queryByText('Caps Lock is on')).not.toBeInTheDocument();

    fireEvent.keyUp(password, { key: 'A', modifierCapsLock: true });
    fireEvent.blur(password);
    expect(screen.queryByText('Caps Lock is on')).not.toBeInTheDocument();
  });

  it('does not offer a way to create an organization', () => {
    renderApp('/login');

    expect(screen.queryByRole('link', { name: /create an organization/i })).not.toBeInTheDocument();
    expect(screen.getByText(/accounts are created by your organization/i)).toBeInTheDocument();
  });

  it('has no registration page any more', async () => {
    const { router } = renderApp('/register');

    // an address that does not exist, for somebody who is not signed in, leads to the sign-in page
    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });
});