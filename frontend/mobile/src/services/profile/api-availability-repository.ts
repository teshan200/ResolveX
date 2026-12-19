/** The staff member's own break, in org-service (`/api/v1/my-break`). */

import { apiConfig } from '@/constants/auth';
import type { AvailabilityState } from '@/types/availability';

import type { AvailabilityRepository } from './repository';

const REQUEST_TIMEOUT_MS = 15000;

type MyBreak = { status: 'NONE' | 'PENDING' | 'APPROVED' | 'REJECTED' | 'ENDED' };

/** A rejected or ended break leaves the person available. */
function toAvailability({ status }: MyBreak): AvailabilityState {
  if (status === 'PENDING') {
    return 'pending';
  }
  return status === 'APPROVED' ? 'unavailable' : 'available';
}

export function createApiAvailabilityRepository(accessToken: string): AvailabilityRepository {
  async function call(method: 'GET' | 'POST'): Promise<Response> {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      return await fetch(`${apiConfig.orgServiceUrl}/api/v1/my-break`, {
        method,
        headers: { Accept: 'application/json', Authorization: `Bearer ${accessToken}` },
        signal: controller.signal,
      });
    } finally {
      clearTimeout(timeout);
    }
  }

  return {
    async getAvailability() {
      const response = await call('GET');
      if (!response.ok) {
        throw new Error(`Break status request failed with ${response.status}`);
      }
      return toAvailability((await response.json()) as MyBreak);
    },
    async requestUnavailability() {
      const response = await call('POST');
      // 409: a request is already open, so there is nothing to send. The next refresh shows it.
      if (!response.ok && response.status !== 409) {
        throw new Error(`Break request failed with ${response.status}`);
      }
    },
  };
}
