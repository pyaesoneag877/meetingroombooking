import { CalendarCheck, Moon, Sun } from 'lucide-react';
import { useEffect, type ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { APP_NAME } from '@/config/app';
import { useTheme } from '@/theme/theme-context';
import { AmbientBackground } from './AmbientBackground';
import { AuthBrandPanel, type AuthVariant } from './AuthBrandPanel';

interface AuthSplitShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer?: ReactNode;
  variant?: AuthVariant;
}

/** A wide card with a brand panel on the left (large screens) and the form on the right. */
export function AuthSplitShell({ title, subtitle, children, footer, variant = 'login' }: AuthSplitShellProps) {
  const { theme, toggleTheme } = useTheme();

  useEffect(() => {
    document.title = `${title} · ${APP_NAME}`;
  }, [title]);

  return (
    <div className="relative isolate flex min-h-dvh flex-col items-center justify-center gap-4 px-4 py-6 sm:py-8">
      <AmbientBackground />

      <div className="glass-strong grid w-full max-w-5xl overflow-hidden rounded-3xl border lg:grid-cols-[5fr_7fr]">
        <AuthBrandPanel variant={variant} />

        <div className="flex flex-col p-6 sm:p-8 lg:p-10">
          <div className="mb-4 flex items-center justify-between">
            <div className="flex items-center gap-3 lg:invisible">
              <div className="grid size-10 place-items-center rounded-xl bg-accent text-accent-ink shadow-sm">
                <CalendarCheck className="size-5" aria-hidden="true" />
              </div>
              <span className="text-lg font-semibold tracking-tight">{APP_NAME}</span>
            </div>
            <Button
              variant="ghost"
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

          <div className="flex flex-1 flex-col justify-center">
            <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
            <p className="mt-1 text-sm text-muted">{subtitle}</p>

            {children}
          </div>
        </div>
      </div>

      {footer && <p className="text-sm text-muted">{footer}</p>}
    </div>
  );
}