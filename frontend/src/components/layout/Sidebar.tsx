import { CalendarCheck, LogOut, X } from 'lucide-react';
import { NavLink } from 'react-router-dom';
import { Button } from '@/components/ui/Button';
import { APP_NAME } from '@/config/app';
import { cn } from '@/lib/cn';
import { navSections } from './nav-items';
import { useAuth } from '@/auth/auth-context';
import { roleLabel } from '@/auth/roles';
import { initials } from '@/lib/text';

interface SidebarProps {
  open: boolean;
  onClose: () => void;
  onNavigate: () => void;
}

export function Sidebar({ open, onClose, onNavigate }: SidebarProps) {
  const { user, isAdmin, signOut } = useAuth();
  const sections = navSections.filter((section) => !section.admin || isAdmin);
  return (
    <aside
      id="app-sidebar"
      aria-label="Main navigation"
      // a closed drawer must not be reachable with the keyboard or a screen reader
      inert={!open}
      className={cn(
        'glass-strong fixed inset-y-0 left-0 z-40 flex w-(--drawer-w) flex-col border-y-0 border-l-0 border-r',
        'transition-transform duration-300 ease-out motion-reduce:transition-none',
        open ? 'translate-x-0' : '-translate-x-full',
      )}
    >
      <div className="flex h-16 shrink-0 items-center justify-between px-4">
        <div className="flex items-center gap-3">
          <div className="grid size-10 place-items-center rounded-xl bg-accent text-accent-ink shadow-sm">
            <CalendarCheck className="size-5" aria-hidden="true" />
          </div>
          <span className="text-lg font-semibold tracking-tight">{APP_NAME}</span>
        </div>
        <Button
          variant="ghost"
          size="icon"
          className="lg:hidden"
          aria-label="Close navigation menu"
          onClick={onClose}
        >
          <X className="size-5" aria-hidden="true" />
        </Button>
      </div>

      <nav className="flex-1 space-y-6 overflow-y-auto px-3 py-2">
        {sections.map((section, index) => (
          <div key={section.title ?? index}>
            {section.title && (
              <p className="mb-2 px-3 text-xs font-semibold tracking-wider text-muted uppercase">
                {section.title}
              </p>
            )}
            <ul className="space-y-1">
              {section.items.map((item) => (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    end={item.end}
                    onClick={onNavigate}
                    className={({ isActive }) =>
                      cn(
                        'flex min-h-11 items-center gap-3 rounded-xl px-3 text-sm font-medium transition-colors',
                        isActive
                          ? 'bg-accent text-accent-ink shadow-sm'
                          : 'text-ink/80 hover:bg-glass hover:text-ink',
                      )
                    }
                  >
                    <item.icon className="size-5 shrink-0" aria-hidden="true" />
                    {item.label}
                  </NavLink>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </nav>

      <div className="shrink-0 border-t border-line p-3">
        <div className="flex items-center gap-3 rounded-xl px-2 py-2">
          <div
            aria-hidden="true"
            className="grid size-10 shrink-0 place-items-center rounded-full bg-accent text-sm font-semibold text-accent-ink"
          >
            {initials(user?.name ?? '')}
          </div>
          <div className="min-w-0">
            <p className="truncate text-sm font-medium">{user?.name}</p>
            <p className="truncate text-xs text-muted">{user ? roleLabel(user.role) : ''}</p>
          </div>
        </div>
        <Button variant="glass" className="mt-2 w-full" onClick={() => void signOut()}>
          <LogOut className="size-4" aria-hidden="true" />
          Sign out
        </Button>
      </div>
    </aside>
  );
}