import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';

interface FilterChipProps {
  selected: boolean;
  onToggle: () => void;
  icon: LucideIcon;
  children: ReactNode;
}

export function FilterChip({ selected, onToggle, icon: Icon, children }: FilterChipProps) {
  return (
    <button
      type="button"
      aria-pressed={selected}
      onClick={onToggle}
      className={cn(
        'inline-flex min-h-9 cursor-pointer items-center gap-2 rounded-full border px-3 text-sm font-medium transition',
        selected
          ? 'border-white/40 bg-accent text-accent-ink shadow-sm'
          : 'border-field-edge bg-field text-ink hover:bg-glass-strong',
      )}
    >
      <Icon className="size-4" aria-hidden="true" />
      {children}
    </button>
  );
}