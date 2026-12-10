import { useFocusEffect } from 'expo-router';
import { useCallback, useMemo, useState } from 'react';

import { useSession } from '@/hooks/use-session';
import { createApiProfileRepository } from '@/services/profile/api-profile-repository';
import type { ProfileData } from '@/types/profile';

export type ProfileStatus = 'loading' | 'ready' | 'error';

/**
 * Loads the signed-in staff member's details. It refreshes whenever the screen regains focus, so a
 * change made by the company shows up without signing in again.
 */
export function useProfile() {
  const { accessToken } = useSession();
  const repository = useMemo(
    () => (accessToken ? createApiProfileRepository(accessToken) : null),
    [accessToken],
  );
  const [status, setStatus] = useState<ProfileStatus>('loading');
  const [profile, setProfile] = useState<ProfileData | null>(null);

  const fetchProfile = useCallback(
    async (isCancelled: () => boolean) => {
      if (!repository) {
        return;
      }
      try {
        const result = await repository.getProfile();
        if (!isCancelled()) {
          setProfile(result);
          setStatus('ready');
        }
      } catch {
        if (!isCancelled()) {
          // A failed background refresh keeps showing the details already loaded.
          setStatus((current) => (current === 'ready' ? current : 'error'));
        }
      }
    },
    [repository],
  );

  useFocusEffect(
    useCallback(() => {
      let cancelled = false;
      void fetchProfile(() => cancelled);
      return () => {
        cancelled = true;
      };
    }, [fetchProfile]),
  );

  const reload = useCallback(() => {
    setStatus('loading');
    void fetchProfile(() => false);
  }, [fetchProfile]);

  return { status, profile, reload };
}
