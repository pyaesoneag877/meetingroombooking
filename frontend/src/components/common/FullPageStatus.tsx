import { Loader2, WifiOff } from 'lucide-react';
import { AmbientBackground } from '@/components/layout/AmbientBackground';
import { Button } from '@/components/ui/Button';
import { GlassCard } from '@/components/ui/GlassCard';

export function FullPageLoading() {
  return (
    <div className="relative isolate grid min-h-dvh place-items-center p-4">
      <AmbientBackground />
      <GlassCard strong role="status" className="flex items-center gap-3 px-6 py-4">
        <Loader2 className="size-5 animate-spin" aria-hidden="true" />
        <span className="text-sm font-medium">Loading your workspace…</span>
      </GlassCard>
    </div>
  );
}

interface ServerUnavailableProps {
  onRetry: () => void;
  onSignOut: () => void;
}

export function ServerUnavailable({ onRetry, onSignOut }: ServerUnavailableProps) {
  return (
    <div className="relative isolate grid min-h-dvh place-items-center p-4">
      <AmbientBackground />
      <GlassCard strong className="flex w-full max-w-md flex-col items-center gap-3 py-10 text-center">
        <div className="grid size-14 place-items-center rounded-2xl bg-accent text-accent-ink shadow-sm">
          <WifiOff className="size-7" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-semibold">Server unavailable</h1>
        <p className="max-w-xs text-sm text-muted">
          We could not reach the server. You are still signed in; try again in a moment.
        </p>
        <div className="mt-2 flex flex-wrap justify-center gap-2">
          <Button onClick={onRetry}>Try again</Button>
          <Button variant="glass" onClick={onSignOut}>
            Use another account
          </Button>
        </div>
      </GlassCard>
    </div>
  );
}