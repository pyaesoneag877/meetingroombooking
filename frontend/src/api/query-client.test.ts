import { describe, expect, it } from 'vitest';
import { ApiRequestError } from './errors';
import { createQueryClient, shouldRetry } from './query-client';

const error = (status: number) => new ApiRequestError({ status, code: 'X', message: 'x' });

describe('shouldRetry', () => {
  it('never asks again after an answer of the 4xx kind', () => {
    for (const status of [400, 401, 403, 404, 409, 429]) {
      expect(shouldRetry(0, error(status))).toBe(false);
    }
  });

  it('asks again, twice at most, after a lost connection or a server error', () => {
    for (const status of [0, 500, 502, 503]) {
      expect(shouldRetry(0, error(status))).toBe(true);
      expect(shouldRetry(1, error(status))).toBe(true);
      expect(shouldRetry(2, error(status))).toBe(false);
    }
  });

  it('does not retry errors that are not from the API', () => {
    expect(shouldRetry(0, new Error('boom'))).toBe(false);
  });

  it('is what the query client uses, and mutations are never retried', () => {
    const defaults = createQueryClient().getDefaultOptions();

    expect(defaults.queries?.retry).toBe(shouldRetry);
    expect(defaults.mutations?.retry).toBe(false);
  });
});