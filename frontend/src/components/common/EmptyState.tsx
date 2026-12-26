import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { GlassCard } from '@/components/ui/GlassCard';

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description: string;
  action?: ReactNode;
}

export function EmptyState({ icon: Icon, title, description, action }: EmptyStateProps) {
  return (
    <GlassCard className="flex flex-col items-center gap-3 py-14 text-center">
      <div className="grid size-14 place-items-center rounded-2xl bg-accent text-accent-ink shadow-sm">
        <Icon className="size-7" aria-hidden="true" />
      </div>
      <h2 className="text-lg font-semibold">{title}</h2>
      <p className="max-w-md text-sm text-muted">{description}</p>
      {action}
    </GlassCard>
  );
}