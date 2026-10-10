import { ApiError } from '../api/client';

/**
 * Retry only when the request never reached the server (network drop), up to 3 tries.
 * Start and end are safe to repeat: a duplicate comes back as a 409 the screens already handle.
 */
export function retryOnNetwork(failureCount: number, err: unknown): boolean {
  return err instanceof ApiError && err.code === 'NETWORK' && failureCount < 3;
}

export function retryDelay(attempt: number): number {
  return Math.min(1000 * 2 ** attempt, 8000);
}
