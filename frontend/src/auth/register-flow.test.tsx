import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { authResponse, failure, owner } from '@/test/fixtures';
import { mockMatchMedia } from '@/test/matchMedia';
import { renderApp } from '@/test/renderApp';
import { server } from '@/test/server';
import { tokenStore } from './token-store';

beforeEach(() => mockMatchMedia(true));

type User = ReturnType<typeof userEvent.setup>;

async function fillRegistration(user: User) {
  await user.type(screen.getByLabelText('Organization name'), 'Acme Corp');
  const zone = screen.getByLabelText('Time zone');
  await user.clear(zone);
  await user.type(zone, 'Asia/Yangon');
  await user.type(screen.getByLabelText('Your name'), 'Aye Aye');
  await user.type(screen.getByLabelText('Email'), 'aye@acme.test');
  await user.type(screen.getByLabelText('Password'), 'Secret123');
  await user.type(screen.getByLabelText('Confirm password'), 'Secret123');
}

describe('registering an organization', () => {
  it('creates the organization, signs the owner in and suggests the organization ID', async () => {
    const user = userEvent.setup();
    const bodies: unknown[] = [];
    server.use(
      http.post('*/api/v1/auth/register', async ({ request }) => {
        bodies.push(await request.json());
        return authResponse(owner, 'access-1', 'refresh-1');
      }),
    );
    renderApp('/register');

    await fillRegistration(user);
    expect(screen.getByLabelText('Organization ID')).toHaveValue('acme-corp');
    await user.click(screen.getByRole('button', { name: 'Create organization' }));

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(bodies).toEqual([
      {
        organizationName: 'Acme Corp',
        slug: 'acme-corp',
        timeZone: 'Asia/Yangon',
        ownerName: 'Aye Aye',
        email: 'aye@acme.test',
        password: 'Secret123',
      },
    ]);
    expect(tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(screen.getByText('Aye Aye')).toBeInTheDocument();
  });

  it('stops suggesting the ID once the person has typed one of their own', async () => {
    const user = userEvent.setup();
    renderApp('/register');

    const slug = screen.getByLabelText('Organization ID');
    await user.type(slug, 'my-own-id');
    await user.type(screen.getByLabelText('Organization name'), 'Acme Corp');

    expect(slug).toHaveValue('my-own-id');
  });

  it('explains what is wrong with the form before asking the server', async () => {
    const user = userEvent.setup();
    let calls = 0;
    server.use(
      http.post('*/api/v1/auth/register', () => {
        calls += 1;
        return authResponse(owner, 'x', 'y');
      }),
    );
    renderApp('/register');

    await user.click(screen.getByRole('button', { name: 'Create organization' }));
    expect(await screen.findByText('Enter the name of your organization')).toBeInTheDocument();
    expect(screen.getByText('Use at least 3 characters')).toBeInTheDocument();
    expect(screen.getByText('Enter your name')).toBeInTheDocument();
    expect(screen.getByText('Enter your email')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Organization ID'), 'Bad Slug');
    await user.type(screen.getByLabelText('Password'), 'short');
    await user.click(screen.getByRole('button', { name: 'Create organization' }));
    expect(await screen.findByText('Use lowercase letters, digits and single hyphens')).toBeInTheDocument();
    expect(screen.getByText('Use 8-72 characters with at least one letter and one number')).toBeInTheDocument();

    await user.clear(screen.getByLabelText('Organization ID'));
    await user.type(screen.getByLabelText('Organization ID'), 'acme-corp');
    await user.clear(screen.getByLabelText('Password'));
    await user.type(screen.getByLabelText('Password'), 'Secret123');
    await user.type(screen.getByLabelText('Confirm password'), 'Different1');
    await user.type(screen.getByLabelText('Organization name'), 'Acme');
    await user.type(screen.getByLabelText('Your name'), 'Aye');
    await user.type(screen.getByLabelText('Email'), 'aye@acme.test');
    await user.click(screen.getByRole('button', { name: 'Create organization' }));
    expect(await screen.findByText('Passwords do not match')).toBeInTheDocument();

    expect(calls).toBe(0);
  });

  it('shows a taken organization ID on the ID field', async () => {
    const user = userEvent.setup();
    server.use(
      http.post('*/api/v1/auth/register', () =>
        failure(409, 'DUPLICATE_RESOURCE', "Organization slug 'acme-corp' is already taken"),
      ),
    );
    renderApp('/register');

    await fillRegistration(user);
    await user.click(screen.getByRole('button', { name: 'Create organization' }));

    expect(await screen.findByText("Organization slug 'acme-corp' is already taken")).toBeInTheDocument();
    expect(screen.getByLabelText('Organization ID')).toHaveAttribute('aria-invalid', 'true');
    expect(tokenStore.hasSession()).toBe(false);
  });
});