import type { ComponentProps } from 'react';
import { cn } from '@/lib/cn';

export function Input({ className, ...props }: ComponentProps<'input'>) {
  return (
    <input
      className={cn(
        'h-11 w-full rounded-xl border border-field-edge bg-field px-3 text-sm text-ink transition outline-none',
        'placeholder:text-muted focus:border-ink/60 focus:ring-2 focus:ring-ink/20',
        className,
      )}
      {...props}
    />
  );
}