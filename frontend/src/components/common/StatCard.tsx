import type { LucideIcon } from 'lucide-react';
import { GlassCard } from '@/components/ui/GlassCard';

interface StatCardProps {
  label: string;
  value: string;
  hint?: string;
  icon: LucideIcon;
}

export function StatCard({ label, value, hint, icon: Icon }: StatCardProps) {
  return (
    <GlassCard className="flex items-start justify-between gap-4">
      <div className="min-w-0">
        <p className="truncate text-sm text-muted">{label}</p>
        <p className="mt-1 text-3xl font-semibold tracking-tight">{value}</p>
        {hint && <p className="mt-1 text-xs text-muted">{hint}</p>}
      </div>
      <div className="grid size-11 shrink-0 place-items-center rounded-xl bg-accent text-accent-ink shadow-sm">
        <Icon className="size-5" aria-hidden="true" />
      </div>
    </GlassCard>
  );
}