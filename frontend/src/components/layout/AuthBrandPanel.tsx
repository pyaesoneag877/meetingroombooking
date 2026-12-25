import { BellRing, CalendarCheck, ShieldCheck, type LucideIcon } from 'lucide-react';
import { APP_NAME } from '@/config/app';

export type AuthVariant = 'login';

interface Benefit {
  icon: LucideIcon;
  title: string;
  text: string;
}

interface PanelContent {
  headline: string;
  description: string;
  benefits: Benefit[];
}

const content: Record<AuthVariant, PanelContent> = {
  login: {
    headline: 'Welcome back.',
    description: 'Pick up where you left off. Your rooms, bookings and approvals are waiting.',
    benefits: [
      {
        icon: CalendarCheck,
        title: 'Everything in one place',
        text: 'Your upcoming bookings and pending approvals are one click away.',
      },
      {
        icon: BellRing,
        title: 'Stay in the loop',
        text: 'Notifications and reminders keep every meeting on track.',
      },
      {
        icon: ShieldCheck,
        title: 'Secure by design',
        text: 'Your session renews by itself and ends when you sign out.',
      },
    ],
  },
};

/** The left side of the card; it stays dark in both themes so the text is always readable. */
export function AuthBrandPanel({ variant = 'login' }: { variant?: AuthVariant }) {
  const { headline, description, benefits } = content[variant];
  return (
    <aside className="relative isolate hidden flex-col justify-between overflow-hidden bg-gradient-to-br from-cocoa via-[#4a2e20] to-[#6a4330] p-10 text-cream lg:flex">
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -top-24 -right-24 -z-10 size-72 rounded-full bg-accent/30 blur-3xl"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -bottom-28 -left-16 -z-10 size-72 rounded-full bg-cream/10 blur-3xl"
      />

      <div>
        <div className="flex items-center gap-3">
          <div className="grid size-10 place-items-center rounded-xl bg-accent text-accent-ink shadow-sm">
            <CalendarCheck className="size-5" aria-hidden="true" />
          </div>
          <span className="text-lg font-semibold tracking-tight">{APP_NAME}</span>
        </div>

        <h2 className="mt-10 text-3xl leading-tight font-semibold tracking-tight">{headline}</h2>
        <p className="mt-3 text-sm text-cream/75">{description}</p>

        <ul className="mt-8 space-y-5">
          {benefits.map(({ icon: Icon, title, text }) => (
            <li key={title} className="flex gap-3">
              <div className="grid size-9 shrink-0 place-items-center rounded-lg bg-cream/10 ring-1 ring-cream/20">
                <Icon className="size-4" aria-hidden="true" />
              </div>
              <div>
                <p className="text-sm font-semibold">{title}</p>
                <p className="text-sm text-cream/70">{text}</p>
              </div>
            </li>
          ))}
        </ul>
      </div>
    </aside>
  );
}