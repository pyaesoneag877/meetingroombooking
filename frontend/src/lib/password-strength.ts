export type StrengthLevel = 0 | 1 | 2 | 3 | 4;

export interface PasswordStrengthResult {
  level: StrengthLevel;
  label: string;
}

const LABELS = ['', 'Too weak', 'Fair', 'Good', 'Strong'] as const;

/** The same rule as the backend (8-72 characters, a letter and a number) is "Fair"; more is better. */
export function passwordStrength(password: string): PasswordStrengthResult {
  if (!password) {
    return { level: 0, label: LABELS[0] };
  }
  const meetsRule =
    password.length >= 8 && password.length <= 72 && /[A-Za-z]/.test(password) && /\d/.test(password);
  if (!meetsRule) {
    return { level: 1, label: LABELS[1] };
  }
  let level = 2;
  if (password.length >= 12) {
    level += 1;
  }
  if ((/[a-z]/.test(password) && /[A-Z]/.test(password)) || /[^A-Za-z0-9]/.test(password)) {
    level += 1;
  }
  const capped = Math.min(level, 4) as StrengthLevel;
  return { level: capped, label: LABELS[capped] };
}