import { createMockProfile } from '@/mock-data/profile';

import type { ProfileRepository } from './repository';

export function createMockProfileRepository(): ProfileRepository {
  return {
    async getProfile() {
      return createMockProfile();
    },
  };
}
