import { useEffect, useState, useSyncExternalStore, type FormEvent } from 'react';
import { authApi } from '@/api/auth';
import { ApiRequestError } from '@/api/errors';
import { refreshSession } from '@/api/session';
import { tokenStore } from '@/auth/token-store';
import { PageHeader } from '@/components/common/PageHeader';
import { Button } from '@/components/ui/Button';
import { GlassCard } from '@/components/ui/GlassCard';
import { Input } from '@/components/ui/Input';

function describeError(call: string, error: unknown) {
  if (error instanceof ApiRequestError) {
    return {
      call,
      failed: true,
      status: error.status,
      code: error.code,
      message: error.message,
      fieldErrors: error.fieldErrors,
    };
  }
  return { call, failed: true, message: String(error) };
}

/** Development only: a bare screen to try the API layer against the real backend. */
export function DevApiPage() {
  const [organizationSlug, setOrganizationSlug] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [output, setOutput] = useState('Nothing called yet.');
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const tokenState = useSyncExternalStore(
    tokenStore.subscribe,
    () =>
      `access token: ${tokenStore.getAccessToken() ? 'yes' : 'no'} · refresh token: ${
        tokenStore.hasSession() ? 'yes' : 'no'
      }`,
  );

  useEffect(
    () => tokenStore.onSessionEnded(() => setNotice('The session ended: the server refused to renew it.')),
    [],
  );

  async function run(call: string, action: () => Promise<unknown>) {
    setBusy(true);
    setNotice(null);
    try {
      setOutput(JSON.stringify({ call, result: await action() }, null, 2));
    } catch (error) {
      setOutput(JSON.stringify(describeError(call, error), null, 2));
    } finally {
      setBusy(false);
    }
  }

  function signIn(event: FormEvent) {
    event.preventDefault();
    void run('POST /auth/login', async () => {
      const auth = await authApi.login({ organizationSlug, email, password });
      tokenStore.setTokens({ accessToken: auth.accessToken, refreshToken: auth.refreshToken });
      return { user: auth.user }; // the tokens are not shown
    });
  }

  function signOut() {
    void run('POST /auth/logout', async () => {
      const refreshToken = tokenStore.getRefreshToken();
      if (refreshToken) {
        await authApi.logout(refreshToken);
      }
      tokenStore.clear();
      return 'signed out';
    });
  }

  return (
    <>
      <PageHeader title="API playground" description="Development only. Try the client against the running backend." />

      <div className="grid gap-4 lg:grid-cols-2">
        <GlassCard>
          <form onSubmit={signIn} className="space-y-3">
            <h2 className="text-lg font-semibold">Sign in</h2>
            <Input
              placeholder="Organization slug"
              aria-label="Organization slug"
              value={organizationSlug}
              onChange={(e) => setOrganizationSlug(e.target.value)}
            />
            <Input
              type="email"
              placeholder="Email"
              aria-label="Email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            <Input
              type="password"
              placeholder="Password"
              aria-label="Password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <Button type="submit" disabled={busy} className="w-full">
              Sign in
            </Button>
          </form>

          <div className="mt-6 space-y-2">
            <p className="text-sm text-muted">{tokenState}</p>
            <div className="flex flex-wrap gap-2">
              <Button variant="glass" disabled={busy} onClick={() => void run('GET /auth/me', authApi.me)}>
                GET /auth/me
              </Button>
              <Button variant="glass" disabled={busy} onClick={() => tokenStore.setAccessToken('broken-token')}>
                Break the access token
              </Button>
              <Button
                variant="glass"
                disabled={busy}
                onClick={() => void run('refresh now', async () => ({ outcome: await refreshSession() }))}
              >
                Refresh now
              </Button>
              <Button variant="ghost" disabled={busy} onClick={signOut}>
                Sign out
              </Button>
            </div>
            {notice && <p className="text-sm font-medium">{notice}</p>}
          </div>
        </GlassCard>

        <GlassCard>
          <h2 className="mb-3 text-lg font-semibold">Result</h2>
          <pre className="max-h-96 overflow-auto rounded-xl bg-glass p-3 text-xs break-words whitespace-pre-wrap">
            {output}
          </pre>
        </GlassCard>
      </div>
    </>
  );
}