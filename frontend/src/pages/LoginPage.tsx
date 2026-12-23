import { zodResolver } from '@hookform/resolvers/zod';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router-dom';
import { z } from 'zod';
import { ApiRequestError } from '@/api/errors';
import { useAuth } from '@/auth/auth-context';
import { AuthShell } from '@/components/layout/AuthShell';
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
  const [showPassword, setShowPassword] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<LoginForm>({
    resolver: zodResolver(schema),
    defaultValues: { organizationSlug: readLastOrganization(), email: '', password: '' },
  });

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
    <AuthShell
      title="Sign in"
      subtitle="Welcome back. Sign in to manage your bookings."
      footer={
        <>
          New here?{' '}
          <Link to="/register" className="font-semibold text-ink underline underline-offset-4">
            Create an organization
          </Link>
        </>
      }
    >
      {endReason === 'expired' && (
        <p role="status" className="mb-4 rounded-xl bg-accent/30 px-3 py-2 text-sm font-medium">
          Your session has ended. Please sign in again.
        </p>
      )}

      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <TextField
          id="organizationSlug"
          label="Organization ID"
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
          autoComplete="current-password"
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
          {...register('password')}
        />

        {formError && <FormError message={formError} />}

        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          Sign in
        </Button>
      </form>
    </AuthShell>
  );
}