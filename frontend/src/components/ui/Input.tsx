import type { ComponentProps } from 'react';
import { cn } from '@/lib/cn';

export function Input({ className, ...props }: ComponentProps<'input'>) {
  return (
    <input
      className={cn(
        'h-11 w-full rounded-xl border border-edge bg-glass px-3 text-sm text-ink transition outline-none',
        'placeholder:text-muted focus:bg-glass-strong focus:ring-2 focus:ring-ink/30',
        className,
      )}
      {...props}
    />
  );
}