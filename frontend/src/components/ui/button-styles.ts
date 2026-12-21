import { cn } from '@/lib/cn';

export type ButtonVariant = 'primary' | 'glass' | 'ghost' | 'danger';
export type ButtonSize = 'sm' | 'md' | 'lg' | 'icon';

const base =
  'inline-flex cursor-pointer items-center justify-center gap-2 rounded-xl font-medium transition ' +
  'disabled:pointer-events-none disabled:opacity-50';

const variants: Record<ButtonVariant, string> = {
  primary:
    'border border-white/40 bg-accent text-accent-ink shadow-md shadow-black/10 ' +
    'hover:brightness-105 active:brightness-95',
  glass: 'glass border text-ink hover:bg-glass-strong',
  ghost: 'text-ink hover:bg-glass',
  danger: 'border border-white/20 bg-red-500/90 text-white hover:bg-red-500',
};

// the medium size is 44px high: the minimum comfortable touch target on a phone
const sizes: Record<ButtonSize, string> = {
  sm: 'h-9 px-3 text-sm',
  md: 'h-11 px-4 text-sm',
  lg: 'h-12 px-6 text-base',
  icon: 'size-11',
};

export function buttonClasses({
  variant = 'primary',
  size = 'md',
  className,
}: { variant?: ButtonVariant; size?: ButtonSize; className?: string } = {}): string {
  return cn(base, variants[variant], sizes[size], className);
}