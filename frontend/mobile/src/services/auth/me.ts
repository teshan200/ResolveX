/**
 * Asks tenant-service who the signed-in person is. The role and company come from the backend,
 * never from the token, and the backend checks every request again.
 */

import { apiConfig } from '@/constants/auth';
import { AuthError } from '@/services/auth/asgardeo';
import type { Me } from '@/types/auth';

const UNREACHABLE = 'We couldn’t reach the server. Check your connection and try again.';
const REJECTED = 'Your sign-in was not accepted. Please sign in again.';
const UNAVAILABLE = 'Something went wrong on our side. Please try again.';

const REQUEST_TIMEOUT_MS = 15000;

export async function fetchMe(accessToken: string): Promise<Me> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  try {
    let response: Response;
    try {
      response = await fetch(`${apiConfig.tenantServiceUrl}/api/v1/me`, {
        headers: { Accept: 'application/json', Authorization: `Bearer ${accessToken}` },
        signal: controller.signal,
      });
    } catch {
      throw new AuthError(UNREACHABLE);
    }
    if (!response.ok) {
      throw new AuthError(response.status === 401 ? REJECTED : UNAVAILABLE);
    }
    try {
      return (await response.json()) as Me;
    } catch {
      throw new AuthError(UNAVAILABLE);
    }
  } finally {
    clearTimeout(timeout);
  }
}

/** Why this account cannot use the staff app, or null when it can. */
export function accessProblem(me: Me): string | null {
  if (!me.registered) {
    return 'This account is not part of a company. Ask your branch manager for access.';
  }
  if (!me.enabled) {
    return 'This account is not active. Ask your branch manager for help.';
  }
  if (me.role !== 'STAFF') {
    return 'This app is for staff. Please use the ResolveX web app instead.';
  }
  return null;
}
