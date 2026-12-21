import type { HTMLAttributes } from 'react';
import { cn } from '@/lib/cn';

export interface GlassCardProps extends HTMLAttributes<HTMLDivElement> {
  /** A more opaque surface, for panels that sit on top of other content. */
  strong?: boolean;
}

export function GlassCard({ strong = false, className, ...props }: GlassCardProps) {
  return (
    <div
      className={cn(strong ? 'glass-strong' : 'glass', 'rounded-2xl border p-5', className)}
      {...props}
    />
  );
}