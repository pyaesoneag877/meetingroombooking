import { zodResolver } from '@hookform/resolvers/zod';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { useMemo, useState, type ChangeEvent } from 'react';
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
import { slugify } from '@/lib/slug';
import { detectTimeZone, isValidTimeZone, listTimeZones } from '@/lib/timezone';

const schema = z
  .object({
    organizationName: z.string().trim().min(1, 'Enter the name of your organization').max(150, 'At most 150 characters'),
    slug: z
      .string()
      .trim()
      .min(3, 'Use at least 3 characters')
      .max(100, 'At most 100 characters')
      .regex(/^[a-z0-9]+(?:-[a-z0-9]+)*$/, 'Use lowercase letters, digits and single hyphens'),
    timeZone: z.string().trim().min(1, 'Choose a time zone').refine(isValidTimeZone, 'Choose a valid time zone'),
    ownerName: z.string().trim().min(1, 'Enter your name').max(150, 'At most 150 characters'),
    email: z.string().trim().min(1, 'Enter your email').email('Enter a valid email').max(255, 'At most 255 characters'),
    password: z.string().regex(/^(?=.*[A-Za-z])(?=.*\d).{8,72}$/, 'Use 8-72 characters with at least one letter and one number'),
    confirmPassword: z.string().min(1, 'Repeat your password'),
  })
  .refine((values) => values.password === values.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

type RegisterForm = z.infer<typeof schema>;

const SERVER_FIELDS = ['organizationName', 'slug', 'timeZone', 'ownerName', 'email', 'password'] as const;

export function RegisterPage() {
  const { signUp } = useAuth();
  const [showPassword, setShowPassword] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
    const timeZones = useMemo(() => listTimeZones(), []);
  const {
    register,
    handleSubmit,
    setError,
    setValue,
    formState: { errors, isSubmitting, dirtyFields },
  } = useForm<RegisterForm>({
    resolver: zodResolver(schema),
    defaultValues: {
      organizationName: '',
      slug: '',
      timeZone: detectTimeZone(),
      ownerName: '',
      email: '',
      password: '',
      confirmPassword: '',
    },
  });

  // the organization ID follows the name until the person types an ID of their own
  const nameField = register('organizationName', {
    onChange: (event: ChangeEvent<HTMLInputElement>) => {
      if (!dirtyFields.slug) {
        setValue('slug', slugify(event.target.value));
      }
    },
  });

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      await signUp({
        organizationName: values.organizationName,
        slug: values.slug,
        timeZone: values.timeZone,
        ownerName: values.ownerName,
        email: values.email,
        password: values.password,
      });
    } catch (error) {
      if (error instanceof ApiRequestError) {
        if (error.code === 'DUPLICATE_RESOURCE') {
          setError('slug', { type: 'server', message: error.message });
        } else if (!applyFieldErrors(error, setError, SERVER_FIELDS)) {
          setFormError(error.message);
        }
      } else {
        setFormError('Something went wrong. Please try again.');
      }
    }
  });

  const passwordToggle = (
    <Button
      variant="ghost"
      size="sm"
      className="size-9 px-0"
      aria-label={showPassword ? 'Hide password' : 'Show password'}
      onClick={() => setShowPassword((shown) => !shown)}
    >
      {showPassword ? <EyeOff className="size-4" aria-hidden="true" /> : <Eye className="size-4" aria-hidden="true" />}
    </Button>
  );

  return (
    <AuthShell
      title="Create your organization"
      subtitle="Set up your workspace in a minute. You become its owner."
      footer={
        <>
          Already have an organization?{' '}
          <Link to="/login" className="font-semibold text-ink underline underline-offset-4">
            Sign in
          </Link>
        </>
      }
    >
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <TextField
          id="organizationName"
          label="Organization name"
          autoComplete="organization"
          error={errors.organizationName?.message}
          {...nameField}
        />
        <TextField
          id="slug"
          label="Organization ID"
          hint="Used to sign in, for example acme-corp"
          autoCapitalize="none"
          spellCheck={false}
          error={errors.slug?.message}
          {...register('slug')}
        />
        <TextField
          id="timeZone"
          label="Time zone"
          list="time-zones"
          autoComplete="off"
          error={errors.timeZone?.message}
          {...register('timeZone')}
        />
        <datalist id="time-zones">
          {timeZones.map((zone) => (
            <option key={zone} value={zone} />
          ))}
        </datalist>
        <TextField
          id="ownerName"
          label="Your name"
          autoComplete="name"
          error={errors.ownerName?.message}
          {...register('ownerName')}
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
          autoComplete="new-password"
          hint="8-72 characters with a letter and a number"
          error={errors.password?.message}
          endAdornment={passwordToggle}
          {...register('password')}
        />
        <TextField
          id="confirmPassword"
          label="Confirm password"
          type={showPassword ? 'text' : 'password'}
          autoComplete="new-password"
          error={errors.confirmPassword?.message}
          {...register('confirmPassword')}
        />

        {formError && <FormError message={formError} />}

        <Button type="submit" size="lg" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          Create organization
        </Button>
      </form>
    </AuthShell>
  );
}