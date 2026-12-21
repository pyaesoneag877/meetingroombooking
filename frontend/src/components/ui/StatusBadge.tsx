import { cn } from '@/lib/cn';

export type BookingStatusKey = 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'COMPLETED' | 'NO_SHOW';

const styles: Record<BookingStatusKey, string> = {
  PENDING: 'bg-amber-400/25 text-amber-900 ring-amber-500/40 dark:text-amber-200',
  CONFIRMED: 'bg-emerald-400/25 text-emerald-900 ring-emerald-500/40 dark:text-emerald-200',
  CANCELLED: 'bg-red-400/25 text-red-900 ring-red-500/40 dark:text-red-200',
  COMPLETED: 'bg-accent/50 text-accent-ink ring-accent dark:bg-accent/25 dark:text-accent',
  NO_SHOW: 'bg-stone-400/25 text-stone-800 ring-stone-500/40 dark:text-stone-200',
};

const labels: Record<BookingStatusKey, string> = {
  PENDING: 'Pending',
  CONFIRMED: 'Confirmed',
  CANCELLED: 'Cancelled',
  COMPLETED: 'Completed',
  NO_SHOW: 'No-show',
};

export function StatusBadge({ status, className }: { status: BookingStatusKey; className?: string }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full px-2.5 py-1 text-xs font-medium ring-1 ring-inset',
        styles[status],
        className,
      )}
    >
      {labels[status]}
    </span>
  );
}