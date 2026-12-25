import { zodResolver } from '@hookform/resolvers/zod';
import { Building2, Eye, EyeOff, Info, Loader2, Lock, LogIn, Mail, ShieldCheck } from 'lucide-react';
import { useEffect, useState, type KeyboardEvent } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { ApiRequestError } from '@/api/errors';
import { useAuth } from '@/auth/auth-context';
import { AuthSplitShell } from '@/components/layout/AuthSplitShell';
import { Button } from '@/components/ui/Button';
import { FormError } from '@/components/ui/FormError';
import { TextField } from '@/components/ui/TextField';
import { applyFieldErrors } from '@/lib/form-errors';

const LAST_ORGANIZATION_KEY = 'last-organization';

const schema = z.object({
  organizationSlug: z.string().trim().min(1, 'Enter your organization ID'),
  email: z.string().trim().min(1, 'Enter your email').email('Enter a valid email'),
  password: z.string().min(1, 'Enter your password'),
});

type LoginForm = z.infer<typeof schema>;

function readLastOrganization(): string {
  try {
    return localStorage.getItem(LAST_ORGANIZATION_KEY) ?? '';
  } catch {
    return '';
  }
}

function rememberOrganization(slug: string): void {
  try {
    localStorage.setItem(LAST_ORGANIZATION_KEY, slug);
  } catch {
    /* nothing to remember it in */
  }
}

export function LoginPage() {
  const { signIn, endReason } = useAuth();
  const [remembered] = useState(readLastOrganization);
  const [showPassword, setShowPassword] = useState(false);
  const [capsLock, setCapsLock] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    setFocus,
    formState: { errors, isSubmitting },
  } = useForm<LoginForm>({
    resolver: zodResolver(schema),
    defaultValues: { organizationSlug: remembered, email: '', password: '' },
  });

  // start typing right away, except on a touch screen where it would pop the keyboard up uninvited
  useEffect(() => {
    if (window.matchMedia('(pointer: coarse)').matches) {
      return;
    }
    setFocus(remembered ? 'email' : 'organizationSlug');
  }, [setFocus, remembered]);

  const passwordField = register('password');
  const updateCapsLock = (event: KeyboardEvent<HTMLInputElement>) =>
    setCapsLock(event.getModifierState('CapsLock'));

  // on success the signed-in state takes the visitor away from this page by itself
  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      await signIn(values);
      rememberOrganization(values.organizationSlug);
    } catch (error) {
      if (error instanceof ApiRequestError) {
        if (!applyFieldErrors(error, setError, ['organizationSlug', 'email', 'password'])) {
          setFormError(error.message);
        }
      } else {
        setFormError('Something went wrong. Please try again.');
      }
    }
  });

  return (
    <AuthSplitShell
      variant="login"
      title="Sign in"
      subtitle="Welcome back. Sign in to manage your bookings."
    >
      {endReason === 'expired' && (
        <p
          role="status"
          className="mt-5 flex items-start gap-2 rounded-xl bg-accent/30 px-3 py-2.5 text-sm font-medium"
        >
          <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          Your session has ended. Please sign in again.
        </p>
      )}

      <form onSubmit={onSubmit} noValidate className="mt-6 space-y-4">
        <TextField
          id="organizationSlug"
          label="Organization ID"
          startIcon={Building2}
          hint="The short ID you chose when you created the organization, for example acme-corp"
          autoComplete="organization"
          autoCapitalize="none"
          spellCheck={false}
          error={errors.organizationSlug?.message}
          {...register('organizationSlug')}
        />
        <TextField
          id="email"
          label="Email"
          type="email"
          startIcon={Mail}
          autoComplete="email"
          autoCapitalize="none"
          spellCheck={false}
          error={errors.email?.message}
          {...register('email')}
        />
        <TextField
          id="password"
          label="Password"
          type={showPassword ? 'text' : 'password'}
          startIcon={Lock}
          autoComplete="current-password"
          hint={capsLock ? 'Caps Lock is on' : undefined}
          error={errors.password?.message}
          endAdornment={
            <Button
              variant="ghost"
              size="sm"
              className="size-9 px-0"
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              onClick={() => setShowPassword((shown) => !shown)}
            >
              {showPassword ? (
                <EyeOff className="size-4" aria-hidden="true" />
              ) : (
                <Eye className="size-4" aria-hidden="true" />
              )}
            </Button>
          }
          {...passwordField}
          onBlur={(event) => {
            setCapsLock(false);
            void passwordField.onBlur(event);
          }}
          onKeyDown={updateCapsLock}
          onKeyUp={updateCapsLock}
        />

        {formError && <FormError message={formError} />}

        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {isSubmitting ? (
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          ) : (
            <LogIn className="size-4" aria-hidden="true" />
          )}
          Sign in
        </Button>
      </form>

      <div className="mt-6 flex items-start gap-2 rounded-xl bg-glass px-3 py-3 text-sm text-muted">
        <ShieldCheck className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        <p>
          Accounts are created by your organization&apos;s administrator. If you do not have one yet, ask your
          administrator.
        </p>
      </div>
    </AuthSplitShell>
  );
}