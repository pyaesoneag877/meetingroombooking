import { cn } from '@/lib/cn';
import { passwordStrength, type StrengthLevel } from '@/lib/password-strength';

const COLORS: Record<StrengthLevel, string> = {
  0: 'bg-line',
  1: 'bg-red-500',
  2: 'bg-amber-500',
  3: 'bg-lime-500',
  4: 'bg-emerald-500',
};

export function PasswordStrength({ password }: { password: string }) {
  const { level, label } = passwordStrength(password);
  if (level === 0) {
    return null;
  }
  return (
    <div className="mt-2">
      <div className="flex gap-1" aria-hidden="true">
        {[1, 2, 3, 4].map((bar) => (
          <span
            key={bar}
            className={cn('h-1.5 flex-1 rounded-full transition-colors', bar <= level ? COLORS[level] : 'bg-line')}
          />
        ))}
      </div>
      <p className="mt-1 text-xs text-muted" aria-live="polite">
        Password strength: {label}
      </p>
    </div>
  );
}