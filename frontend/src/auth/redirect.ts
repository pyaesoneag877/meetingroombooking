/**
 * Where to go after signing in: only a path inside this application is accepted, so that a crafted
 * link cannot send somebody to another site, and never back to the sign-in pages themselves.
 */
export function safeNext(value: string | null): string {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) {
    return '/';
  }
  if (/^\/(login|register)(?:[/?#]|$)/.test(value)) {
    return '/';
  }
  return value;
}