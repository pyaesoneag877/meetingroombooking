import { Link } from 'react-router-dom';
import { buttonClasses } from '@/components/ui/button-styles';
import { GlassCard } from '@/components/ui/GlassCard';

export function NotFoundPage() {
  return (
    <GlassCard className="mx-auto mt-10 flex max-w-lg flex-col items-center gap-4 py-14 text-center">
      <p className="text-6xl font-semibold tracking-tight">404</p>
      <p className="text-lg font-semibold">Page not found</p>
      <p className="text-sm text-muted">The page you are looking for does not exist or was moved.</p>
      <Link to="/" className={buttonClasses({ variant: 'primary' })}>
        Back to the dashboard
      </Link>
    </GlassCard>
  );
}