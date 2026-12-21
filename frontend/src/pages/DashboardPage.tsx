import { Bell, CalendarCheck, ClipboardCheck, DoorOpen, Plus } from 'lucide-react';
import { Link } from 'react-router-dom';
import { PageHeader } from '@/components/common/PageHeader';
import { StatCard } from '@/components/common/StatCard';
import { buttonClasses } from '@/components/ui/button-styles';
import { GlassCard } from '@/components/ui/GlassCard';
import { StatusBadge, type BookingStatusKey } from '@/components/ui/StatusBadge';

const stats = [
  { label: "Today's bookings", value: '12', hint: '+3 compared with yesterday', icon: CalendarCheck },
  { label: 'Awaiting approval', value: '4', hint: 'An admin has to review them', icon: ClipboardCheck },
  { label: 'Rooms free now', value: '7 / 10', hint: 'Updated just now', icon: DoorOpen },
  { label: 'Unread notifications', value: '3', hint: 'The latest arrived 5 min ago', icon: Bell },
];

const upcoming: { title: string; room: string; time: string; status: BookingStatusKey }[] = [
  { title: 'Sprint planning', room: 'Boardroom A', time: '09:00 – 10:00', status: 'CONFIRMED' },
  { title: 'Client workshop', room: 'Studio 2', time: '11:00 – 12:30', status: 'PENDING' },
  { title: 'Design review', room: 'Huddle 1', time: '14:00 – 14:45', status: 'CONFIRMED' },
  { title: 'Weekly sync', room: 'Boardroom B', time: '16:00 – 16:30', status: 'CANCELLED' },
];

export function DashboardPage() {
  return (
    <>
      <PageHeader
        title="Dashboard"
        description="A quick look at what is happening in your rooms today."
        actions={
          <Link to="/rooms" className={buttonClasses({ variant: 'primary' })}>
            <Plus className="size-4" aria-hidden="true" />
            New booking
          </Link>
        }
      />

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {stats.map((stat) => (
          <StatCard key={stat.label} {...stat} />
        ))}
      </div>

      <GlassCard className="mt-6">
        <div className="mb-4 flex items-center justify-between gap-3">
          <h2 className="text-lg font-semibold">Upcoming today</h2>
          <span className="text-xs text-muted">Sample data</span>
        </div>
        <ul className="divide-y divide-line">
          {upcoming.map((item) => (
            <li
              key={item.title}
              className="flex flex-col gap-2 py-3 first:pt-0 last:pb-0 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="min-w-0">
                <p className="truncate font-medium">{item.title}</p>
                <p className="truncate text-sm text-muted">
                  {item.room} · {item.time}
                </p>
              </div>
              <StatusBadge status={item.status} className="self-start sm:self-auto" />
            </li>
          ))}
        </ul>
      </GlassCard>
    </>
  );
}