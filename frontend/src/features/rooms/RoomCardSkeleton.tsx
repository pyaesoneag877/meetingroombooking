import { GlassCard } from '@/components/ui/GlassCard';

export function RoomCardSkeleton() {
  return (
    <GlassCard data-testid="room-skeleton" aria-hidden="true" className="animate-pulse overflow-hidden p-0">
      <div className="aspect-[16/10] bg-glass-strong" />
      <div className="space-y-3 p-4">
        <div className="h-5 w-2/3 rounded bg-glass-strong" />
        <div className="h-4 w-1/2 rounded bg-glass-strong" />
        <div className="h-8 w-full rounded bg-glass-strong" />
      </div>
    </GlassCard>
  );
}