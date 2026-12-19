import type { AvailabilityState } from '@/types/availability';
import type { ProfileData } from '@/types/profile';

/**
 * Data-access contract for the Profile screen. Replace the mock implementation with one that
 * calls the real API; the UI and state only depend on these interfaces.
 */
export type ProfileRepository = {
  getProfile(): Promise<ProfileData>;
};

export type AvailabilityRepository = {
  /** Where the staff member stands now, including the Branch Manager's decision. */
  getAvailability(): Promise<AvailabilityState>;
  /**
   * Records a request to become unavailable. Resolving means the request was submitted,
   * not approved: the decision shows up in a later `getAvailability`.
   */
  requestUnavailability(): Promise<void>;
};
