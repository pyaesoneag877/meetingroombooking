import { useCallback, useEffect, useState } from 'react';
import { Outlet } from 'react-router-dom';
import { useMediaQuery } from '@/hooks/useMediaQuery';
import { cn } from '@/lib/cn';
import { AmbientBackground } from './AmbientBackground';
import { Sidebar } from './Sidebar';
import { Topbar } from './Topbar';

// the same breakpoint as Tailwind's "lg"
const DESKTOP_QUERY = '(min-width: 64rem)';
const STORAGE_KEY = 'sidebar-open';

function readDesktopOpen(): boolean {
  try {
    return localStorage.getItem(STORAGE_KEY) !== 'false';
  } catch {
    return true;
  }
}

/**
 * A push drawer: opening the sidebar moves the page aside instead of covering it.
 * On a desktop the page makes room with a left margin (and the choice is remembered);
 * on a phone or tablet the whole page slides to the right and the visible rest of it closes the drawer.
 */
export function AppLayout() {
  const isDesktop = useMediaQuery(DESKTOP_QUERY);
  const [desktopOpen, setDesktopOpen] = useState(readDesktopOpen);
  const [mobileOpen, setMobileOpen] = useState(false);
  const open = isDesktop ? desktopOpen : mobileOpen;

  const setOpen = useCallback(
    (value: boolean) => {
      if (isDesktop) {
        setDesktopOpen(value);
        try {
          localStorage.setItem(STORAGE_KEY, String(value));
        } catch {
          /* the choice just is not remembered */
        }
      } else {
        setMobileOpen(value);
      }
    },
    [isDesktop],
  );

  const handleNavigate = useCallback(() => {
    // choosing a destination on a small screen puts the page back in front
    if (!isDesktop) {
      setMobileOpen(false);
    }
  }, [isDesktop]);

  // Escape closes the drawer on a small screen
  useEffect(() => {
    if (!open || isDesktop) {
      return;
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setMobileOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, isDesktop]);

  // the page behind an open drawer must not scroll
  useEffect(() => {
    if (!open || isDesktop) {
      return;
    }
    const previous = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = previous;
    };
  }, [open, isDesktop]);

  const drawerCoversPage = !isDesktop && mobileOpen;

  return (
    <div className="relative isolate min-h-dvh overflow-x-clip">
      <AmbientBackground />

      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:top-4 focus:left-4 focus:z-50 focus:rounded-lg focus:bg-accent focus:px-4 focus:py-2 focus:text-accent-ink"
      >
        Skip to content
      </a>

      <Sidebar open={open} onClose={() => setOpen(false)} onNavigate={handleNavigate} />

      {/* the part of the page that stays visible next to an open drawer on a small screen */}
      <div
        aria-hidden="true"
        data-testid="drawer-overlay"
        onClick={() => setOpen(false)}
        className={cn(
          'fixed inset-y-0 right-0 left-(--drawer-w) z-30 bg-black/30 backdrop-blur-[2px] transition-opacity duration-300 lg:hidden',
          open ? 'opacity-100' : 'pointer-events-none opacity-0',
        )}
      />

      <div
        data-testid="page"
        inert={drawerCoversPage}
        className={cn(
          'min-h-dvh min-w-0 transition-[translate,margin-left] duration-300 ease-out motion-reduce:transition-none',
          open && 'max-lg:translate-x-(--drawer-w) lg:ml-(--drawer-w)',
        )}
      >
        <Topbar open={open} onToggle={() => setOpen(!open)} />
        <main
          id="main"
          tabIndex={-1}
          className="mx-auto w-full max-w-7xl px-3 pt-4 pb-[max(2.5rem,env(safe-area-inset-bottom))] outline-none sm:px-4 lg:px-6"
        >
          <Outlet />
        </main>
      </div>
    </div>
  );
}