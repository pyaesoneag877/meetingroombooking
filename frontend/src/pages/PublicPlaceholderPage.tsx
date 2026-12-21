import { Link } from 'react-router-dom';
import { AmbientBackground } from '@/components/layout/AmbientBackground';
import { buttonClasses } from '@/components/ui/button-styles';
import { GlassCard } from '@/components/ui/GlassCard';
import { APP_NAME } from '@/config/app';

interface PublicPlaceholderPageProps {
  title: string;
  description: string;
}

export function PublicPlaceholderPage({ title, description }: PublicPlaceholderPageProps) {
  return (
    <div className="relative isolate grid min-h-dvh place-items-center p-4">
      <AmbientBackground />
      <GlassCard strong className="w-full max-w-md text-center">
        <p className="text-sm font-semibold tracking-wider text-muted uppercase">{APP_NAME}</p>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight">{title}</h1>
        <p className="mt-2 text-sm text-muted">{description}</p>
        <Link to="/" className={`${buttonClasses({ variant: 'primary' })} mt-6 w-full`}>
          Open the app preview
        </Link>
      </GlassCard>
    </div>
  );
}