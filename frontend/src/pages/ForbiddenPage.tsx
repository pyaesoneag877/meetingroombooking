import { ShieldAlert } from 'lucide-react';
import { Link } from 'react-router-dom';
import { buttonClasses } from '@/components/ui/button-styles';
import { GlassCard } from '@/components/ui/GlassCard';

export function ForbiddenPage() {
  return (
    <GlassCard className="mx-auto mt-10 flex max-w-lg flex-col items-center gap-3 py-14 text-center">
      <div className="grid size-14 place-items-center rounded-2xl bg-accent text-accent-ink shadow-sm">
        <ShieldAlert className="size-7" aria-hidden="true" />
      </div>
      <h1 className="text-xl font-semibold">Access denied</h1>
      <p className="text-sm text-muted">Only administrators can open this page.</p>
      <Link to="/" className={buttonClasses({ variant: 'primary' })}>
        Back to the dashboard
      </Link>
    </GlassCard>
  );
}