import { Bell, Menu, Moon, Sun } from 'lucide-react';
import { useEffect } from 'react';
import { Link, useMatches } from 'react-router-dom';
import { Button } from '@/components/ui/Button';
import { buttonClasses } from '@/components/ui/button-styles';
import { APP_NAME } from '@/config/app';
import { useTheme } from '@/theme/theme-context';

interface RouteHandle {
  title?: string;
}

function useRouteTitle(): string {
  const matches = useMatches();
  for (let i = matches.length - 1; i >= 0; i -= 1) {
    const handle = matches[i].handle as RouteHandle | undefined;
    if (handle?.title) {
      return handle.title;
    }
  }
  return APP_NAME;
}

interface TopbarProps {
  open: boolean;
  onToggle: () => void;
  /** Number of unread notifications; the badge is hidden at 0. */
  unread?: number;
}

export function Topbar({ open, onToggle, unread = 0 }: TopbarProps) {
  const title = useRouteTitle();
  const { theme, toggleTheme } = useTheme();

  useEffect(() => {
    document.title = title === APP_NAME ? APP_NAME : `${title} · ${APP_NAME}`;
  }, [title]);

  return (
    <header className="glass sticky top-3 z-20 mx-3 mt-3 flex h-14 items-center gap-2 rounded-2xl border px-2 sm:px-3 lg:mx-6">
      <Button
        variant="ghost"
        size="icon"
        aria-label="Toggle navigation menu"
        aria-controls="app-sidebar"
        aria-expanded={open}
        onClick={onToggle}
      >
        <Menu className="size-5" aria-hidden="true" />
      </Button>

      <span data-testid="topbar-title" className="min-w-0 flex-1 truncate text-base font-semibold">
        {title}
      </span>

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

      <Link
        to="/notifications"
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        className={`${buttonClasses({ variant: 'ghost', size: 'icon' })} relative`}
      >
        <Bell className="size-5" aria-hidden="true" />
        {unread > 0 && (
          <span className="absolute top-1.5 right-1.5 grid min-w-5 place-items-center rounded-full bg-accent px-1 text-[0.7rem] leading-5 font-semibold text-accent-ink">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </Link>
    </header>
  );
}