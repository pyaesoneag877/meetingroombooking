import { TriangleAlert } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { GlassCard } from '@/components/ui/GlassCard';

export function ErrorState({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <GlassCard role="alert" className="flex flex-col items-center gap-3 py-12 text-center">
      <div className="grid size-14 place-items-center rounded-2xl bg-accent text-accent-ink shadow-sm">
        <TriangleAlert className="size-7" aria-hidden="true" />
      </div>
      <p className="text-lg font-semibold">Something went wrong</p>
      <p className="max-w-md text-sm text-muted">{message}</p>
      <Button onClick={onRetry}>Try again</Button>
    </GlassCard>
  );
}