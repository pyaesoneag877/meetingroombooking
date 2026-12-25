import { CalendarCheck, Moon, Sun } from 'lucide-react';
import { useEffect, type ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { GlassCard } from '@/components/ui/GlassCard';
import { APP_NAME } from '@/config/app';
import { cn } from '@/lib/cn';
import { useTheme } from '@/theme/theme-context';
import { AmbientBackground } from './AmbientBackground';

interface AuthShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer?: ReactNode;
  wide?: boolean;
}

/** The frame of the pages for people who are not signed in yet. */
export function AuthShell({ title, subtitle, children, footer, wide = false }: AuthShellProps) {
  const { theme, toggleTheme } = useTheme();

  useEffect(() => {
    document.title = `${title} · ${APP_NAME}`;
  }, [title]);

  return (
    <div className="relative isolate flex min-h-dvh flex-col items-center justify-center gap-5 px-4 py-10">
      <AmbientBackground />
      <div className="absolute top-4 right-4">
        <Button
          variant="glass"
          size="icon"
          aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
          onClick={toggleTheme}
        >
          {theme === 'dark' ? (
            <Sun className="size-5" aria-hidden="true" />
          ) : (
            <Moon className="size-5" aria-hidden="true" />
          )}
        </Button>
      </div>

      <GlassCard strong className={cn('w-full p-6 sm:p-8', wide ? 'max-w-2xl' : 'max-w-md')}>
        <div className="mb-6 flex items-center gap-3">
          <div className="grid size-10 place-items-center rounded-xl bg-accent text-accent-ink shadow-sm">
            <CalendarCheck className="size-5" aria-hidden="true" />
          </div>
          <span className="text-lg font-semibold tracking-tight">{APP_NAME}</span>
        </div>
        <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
        <p className="mt-1 mb-6 text-sm text-muted">{subtitle}</p>
        {children}
      </GlassCard>

      {footer && <p className="text-sm text-muted">{footer}</p>}
    </div>
  );
}