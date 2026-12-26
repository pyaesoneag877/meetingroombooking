import type { ComponentProps } from 'react';
import { cn } from '@/lib/cn';

export function Select({ className, ...props }: ComponentProps<'select'>) {
  return (
    <select
      className={cn(
        'h-11 w-full cursor-pointer rounded-xl border border-field-edge bg-field px-3 text-sm text-ink transition outline-none',
        'focus:border-ink/60 focus:ring-2 focus:ring-ink/20',
        className,
      )}
      {...props}
    />
  );
}