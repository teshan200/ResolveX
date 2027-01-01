import { useMemo } from 'react';

import { useSession } from '@/hooks/use-session';
import { createApiTicketsRepository } from '@/services/tickets/api-repository';
import type { TicketsReader } from '@/services/tickets/repository';

/** The signed-in staff member's tickets, or null when there is no session. */
export function useTicketsRepository(): TicketsReader | null {
  const { accessToken } = useSession();
  return useMemo(
    () => (accessToken ? createApiTicketsRepository(accessToken) : null),
    [accessToken],
  );
}
