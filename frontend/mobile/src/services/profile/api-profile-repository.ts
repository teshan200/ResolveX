/** The staff member's own details, from org-service (`/api/v1/my-profile`). */

import { apiConfig } from '@/constants/auth';
import type { StaffDetails } from '@/types/profile';

import type { ProfileRepository } from './repository';

const REQUEST_TIMEOUT_MS = 15000;

export function createApiProfileRepository(accessToken: string): ProfileRepository {
  return {
    async getProfile() {
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
      try {
        const response = await fetch(`${apiConfig.orgServiceUrl}/api/v1/my-profile`, {
          headers: { Accept: 'application/json', Authorization: `Bearer ${accessToken}` },
          signal: controller.signal,
        });
        if (!response.ok) {
          throw new Error(`Profile request failed with ${response.status}`);
        }
        return { staff: (await response.json()) as StaffDetails };
      } finally {
        clearTimeout(timeout);
      }
    },
  };
}
