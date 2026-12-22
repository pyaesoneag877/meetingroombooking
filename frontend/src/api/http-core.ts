import { API_BASE } from './config';
import { ApiRequestError, type FieldViolation } from './errors';

type QueryScalar = string | number | boolean;
export type QueryValue = QueryScalar | null | undefined | readonly QueryScalar[];

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  /** Empty, null and undefined values are left out; an array becomes a repeated parameter. */
  query?: Record<string, QueryValue>;
  /** Sent as JSON, or as it is when it is FormData (a file upload). */
  body?: unknown;
  /** Send the access token and renew it when it has expired. Defaults to true. */
  auth?: boolean;
  signal?: AbortSignal;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function buildUrl(path: string, query: RequestOptions['query']): string {
  // an absolute URL, so that it also works outside a browser page (tests)
  const url = new URL(`${API_BASE}${path}`, window.location.origin);
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      const values = Array.isArray(value)
        ? (value as readonly QueryScalar[])
        : [value as QueryScalar | null | undefined];
      for (const item of values) {
        if (item !== null && item !== undefined && item !== '') {
          url.searchParams.append(key, String(item));
        }
      }
    }
  }
  return url.toString();
}

function parseFieldErrors(value: unknown): FieldViolation[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value
    .filter(isRecord)
    .filter((item) => typeof item.field === 'string' && typeof item.message === 'string')
    .map((item) => ({ field: item.field as string, message: item.message as string }));
}

function toApiError(status: number, payload: unknown): ApiRequestError {
  if (isRecord(payload) && typeof payload.code === 'string' && typeof payload.message === 'string') {
    return new ApiRequestError({
      status,
      code: payload.code,
      message: payload.message,
      path: typeof payload.path === 'string' ? payload.path : undefined,
      fieldErrors: parseFieldErrors(payload.fieldErrors),
    });
  }
  // not an answer of our backend (a proxy error page, for example)
  return new ApiRequestError({
    status,
    code: `HTTP_${status}`,
    message:
      status >= 500
        ? 'The server had a problem. Please try again in a moment.'
        : `The request failed (${status}).`,
  });
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

/** One call, no renewal of tokens: the unwrapped data on success, an ApiRequestError otherwise. */
export async function sendRequest<T>(
  path: string,
  options: RequestOptions,
  accessToken: string | null,
): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  let body: BodyInit | undefined;
  if (options.body instanceof FormData) {
    body = options.body; // the browser sets the multipart boundary itself
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }
  if (accessToken) {
    headers.Authorization = `Bearer ${accessToken}`;
  }

  let response: Response;
  try {
    response = await fetch(buildUrl(path, options.query), {
      method: options.method ?? 'GET',
      headers,
      body,
      signal: options.signal,
    });
  } catch (cause) {
    if (isAbortError(cause)) {
      throw cause; // a cancelled call is not a failure
    }
    throw new ApiRequestError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Could not reach the server. Check your connection and try again.',
    });
  }

  const text = await response.text();
  let payload: unknown;
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch {
      payload = undefined;
    }
  }

  if (!response.ok) {
    throw toApiError(response.status, payload);
  }
  if (isRecord(payload) && typeof payload.success === 'boolean' && 'data' in payload) {
    return (payload.data ?? undefined) as T;
  }
  return payload as T;
}