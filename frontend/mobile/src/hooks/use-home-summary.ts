import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';

import { createMockHomeRepository } from '@/services/home/mock-repository';
import type { HomeRepository } from '@/services/home/repository';
import type { HomeSummary } from '@/types/home';

export type HomeSummaryStatus = 'loading' | 'ready' | 'error';

// Swap this for a repository backed by the real API when it exists.
const defaultRepository = createMockHomeRepository();

/**
 * Loads the data shown on the Home screen. It refreshes whenever the screen regains focus (for
 * example after claiming a ticket), without showing the loading state again.
 */
export function useHomeSummary(repository: HomeRepository = defaultRepository) {
  const [status, setStatus] = useState<HomeSummaryStatus>('loading');
  const [summary, setSummary] = useState<HomeSummary | null>(null);

  const fetchSummary = useCallback(
    async (isCancelled: () => boolean) => {
      try {
        const result = await repository.getSummary();
        if (!isCancelled()) {
          setSummary(result);
          setStatus('ready');
        }
      } catch {
        if (!isCancelled()) {
          // A failed background refresh keeps showing the data already loaded.
          setStatus((current) => (current === 'ready' ? current : 'error'));
        }
      }
    },
    [repository],
  );

  useFocusEffect(
    useCallback(() => {
      let cancelled = false;
      void fetchSummary(() => cancelled);
      return () => {
        cancelled = true;
      };
    }, [fetchSummary]),
  );

  const reload = useCallback(() => {
    setStatus('loading');
    void fetchSummary(() => false);
  }, [fetchSummary]);

  return { status, summary, reload };
}
