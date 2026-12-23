import type { FieldValues, Path, UseFormSetError } from 'react-hook-form';
import type { ApiRequestError } from '@/api/errors';

/** Puts the complaints of the server next to the fields they are about; false when none belonged to a field. */
export function applyFieldErrors<T extends FieldValues>(
  error: ApiRequestError,
  setError: UseFormSetError<T>,
  fields: readonly Path<T>[],
): boolean {
  let applied = false;
  for (const violation of error.fieldErrors) {
    const field = fields.find((candidate) => candidate === violation.field);
    if (field) {
      setError(field, { type: 'server', message: violation.message });
      applied = true;
    }
  }
  return applied;
}