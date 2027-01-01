import { useMemo } from 'react';

import { useSession } from '@/hooks/use-session';
import { createApiTicketsRepository } from '@/services/tickets/api-repository';
import type { TicketsRepository } from '@/services/tickets/repository';

/** The signed-in staff member's tickets, or null when there is no session. */
export function useTicketsRepository(): TicketsRepository | null {
  const { accessToken } = useSession();
  return useMemo(
    () => (accessToken ? createApiTicketsRepository(accessToken) : null),
    [accessToken],
  );
}
