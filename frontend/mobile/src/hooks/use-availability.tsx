import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { Alert, AppState } from 'react-native';

import { useSession } from '@/hooks/use-session';
import { createApiAvailabilityRepository } from '@/services/profile/api-availability-repository';
import type { AvailabilityState } from '@/types/availability';
import { reduceAvailability } from '@/utils/availability';
import type { AvailabilityEvent } from '@/utils/availability';

/** How often the Branch Manager's decision is checked for while the app is open. */
const REFRESH_INTERVAL_MS = 15000;

type AvailabilityContextValue = {
  availability: AvailabilityState;
  /** The staff member asks to become unavailable. Only valid while available. */
  requestUnavailability: () => void;
};

const AvailabilityContext = createContext<AvailabilityContextValue | null>(null);

/**
 * Single source of truth for availability. Lives above the tab navigator so the state survives
 * tab switches, and resets when the session ends. It never touches the session timer. The
 * decision is the backend's: the app only asks for it.
 */
export function AvailabilityProvider({ children }: { children: ReactNode }) {
  const { status: sessionStatus, accessToken } = useSession();
  const isSignedIn = sessionStatus === 'active';
  const [availability, setAvailability] = useState<AvailabilityState>('available');
  const [wasSignedIn, setWasSignedIn] = useState(false);
  const repository = useMemo(
    () => (accessToken ? createApiAvailabilityRepository(accessToken) : null),
    [accessToken],
  );
  // Counts requests sent, so that an answer asked for before one of them is not applied after it.
  const requestCount = useRef(0);
  const sending = useRef(false);

  // Start from `available` whenever a session starts or ends.
  if (isSignedIn !== wasSignedIn) {
    setWasSignedIn(isSignedIn);
    setAvailability('available');
  }

  const dispatch = useCallback((event: AvailabilityEvent) => {
    setAvailability((current) => reduceAvailability(current, event));
  }, []);

  useEffect(() => {
    if (!isSignedIn || !repository) {
      return;
    }
    let cancelled = false;
    const refresh = () => {
      if (sending.current) {
        return;
      }
      const asked = requestCount.current;
      repository
        .getAvailability()
        .then((current) => {
          if (!cancelled && asked === requestCount.current) {
            setAvailability(current);
          }
        })
        // Keep what is shown; the next refresh tries again.
        .catch(() => {});
    };
    refresh();
    const timer = setInterval(refresh, REFRESH_INTERVAL_MS);
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        refresh();
      }
    });
    return () => {
      cancelled = true;
      clearInterval(timer);
      subscription.remove();
    };
  }, [isSignedIn, repository]);

  const requestUnavailability = useCallback(() => {
    if (availability !== 'available' || !repository || sending.current) {
      return;
    }
    sending.current = true;
    requestCount.current += 1;
    dispatch({ type: 'requestUnavailability' });
    repository
      .requestUnavailability()
      .catch(() => {
        dispatch({ type: 'requestFailed' });
        Alert.alert('Request not sent', 'We couldn’t send your request. Please try again.');
      })
      .finally(() => {
        sending.current = false;
      });
  }, [availability, dispatch, repository]);

  const value = useMemo(
    () => ({ availability, requestUnavailability }),
    [availability, requestUnavailability],
  );

  return <AvailabilityContext.Provider value={value}>{children}</AvailabilityContext.Provider>;
}

export function useAvailability() {
  const context = useContext(AvailabilityContext);
  if (!context) {
    throw new Error('useAvailability must be used within an AvailabilityProvider');
  }
  return context;
}
