export interface FieldViolation {
  field: string;
  message: string;
}

export interface ApiRequestErrorInit {
  status: number;
  code: string;
  message: string;
  path?: string;
  fieldErrors?: FieldViolation[];
}

/** Every failed call ends up as one of these, whatever went wrong. */
export class ApiRequestError extends Error {
  /** The HTTP status, or 0 when the server could not be reached at all. */
  readonly status: number;
  /** The machine-readable code of the backend, e.g. VALIDATION_FAILED or BOOKING_CONFLICT. */
  readonly code: string;
  readonly path: string | undefined;
  readonly fieldErrors: FieldViolation[];

  constructor(init: ApiRequestErrorInit) {
    super(init.message);
    this.name = 'ApiRequestError';
    this.status = init.status;
    this.code = init.code;
    this.path = init.path;
    this.fieldErrors = init.fieldErrors ?? [];
  }

  get isNetworkError(): boolean {
    return this.status === 0;
  }

  /** The complaint about one form field, if the server made one. */
  fieldMessage(field: string): string | undefined {
    return this.fieldErrors.find((violation) => violation.field === field)?.message;
  }
}

export function isApiRequestError(error: unknown): error is ApiRequestError {
  return error instanceof ApiRequestError;
}