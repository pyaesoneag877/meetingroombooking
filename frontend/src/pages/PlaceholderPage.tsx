import { Hammer, type LucideIcon } from 'lucide-react';
import { PageHeader } from '@/components/common/PageHeader';
import { GlassCard } from '@/components/ui/GlassCard';

interface PlaceholderPageProps {
  title: string;
  description: string;
  /** When this screen is built, e.g. "Day 33". */
  day: string;
  icon?: LucideIcon;
}

export function PlaceholderPage({ title, description, day, icon: Icon = Hammer }: PlaceholderPageProps) {
  return (
    <>
      <PageHeader title={title} description={description} />
      <GlassCard className="flex flex-col items-center gap-3 py-16 text-center">
        <div className="grid size-14 place-items-center rounded-2xl bg-accent text-accent-ink shadow-sm">
          <Icon className="size-7" aria-hidden="true" />
        </div>
        <p className="text-lg font-semibold">This screen is coming</p>
        <p className="max-w-md text-sm text-muted">It is planned for {day} of the build.</p>
      </GlassCard>
    </>
  );
}