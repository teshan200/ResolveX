import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { AppState } from 'react-native';
import type { ReactNode } from 'react';

import { SESSION_TIMEOUT_MS } from '@/constants/session';
import { AuthError, signInWithPassword } from '@/services/auth/asgardeo';
import { accessProblem, fetchMe } from '@/services/auth/me';
import { clearSession, restoreSession, saveSession } from '@/services/auth/session';
import type { Me } from '@/types/auth';

/** `restoring` only lasts while a remembered sign-in is being checked at startup. */
export type SessionStatus = 'restoring' | 'signedOut' | 'active' | 'expired';

type SessionContextValue = {
  status: SessionStatus;
  /** The signed-in staff member, or null when there is no session. */
  user: Me | null;
  /** For calls to the backend. Null when there is no session. */
  accessToken: string | null;
  /**
   * Signs in and starts a session with a single deadline. Throws an AuthError, and starts nothing,
   * when the password is wrong or the account cannot use the staff app. With `remember`, the
   * session survives restarting the app until its token expires.
   */
  signIn: (email: string, password: string, remember: boolean) => Promise<void>;
  /** Clears the session, its timer and the remembered sign-in. */
  signOut: () => void;
};

const SessionContext = createContext<SessionContextValue | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<SessionStatus>('restoring');
  const [expiresAt, setExpiresAt] = useState<number | null>(null);

  const [user, setUser] = useState<Me | null>(null);
  const [accessToken, setAccessToken] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    void restoreSession().then((restored) => {
      if (cancelled) {
        return;
      }
      if (restored) {
        setUser(restored.user);
        setAccessToken(restored.accessToken);
        setExpiresAt(restored.expiresAt);
      }
      setStatus(restored ? 'active' : 'signedOut');
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const signIn = useCallback(async (email: string, password: string, remember: boolean) => {
    const tokens = await signInWithPassword(email, password);
    const me = await fetchMe(tokens.accessToken);
    const problem = accessProblem(me);
    if (problem) {
      throw new AuthError(problem);
    }
    await (remember ? saveSession(tokens) : clearSession());
    setUser(me);
    setAccessToken(tokens.accessToken);
    setExpiresAt(Date.now() + SESSION_TIMEOUT_MS);
    setStatus('active');
  }, []);

  const signOut = useCallback(() => {
    void clearSession();
    setUser(null);
    setAccessToken(null);
    setExpiresAt(null);
    setStatus('signedOut');
  }, []);

  // One timer per session deadline; it is not tied to any screen.
  useEffect(() => {
    if (status !== 'active' || expiresAt === null) {
      return;
    }
    const expire = () => {
      void clearSession();
      setUser(null);
      setAccessToken(null);
      setExpiresAt(null);
      setStatus('expired');
    };
    const timer = setTimeout(expire, Math.max(0, expiresAt - Date.now()));
    // Timers can be suspended while the app is backgrounded; re-check the deadline on resume.
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active' && Date.now() >= expiresAt) {
        expire();
      }
    });
    return () => {
      clearTimeout(timer);
      subscription.remove();
    };
  }, [status, expiresAt]);

  const value = useMemo(
    () => ({ status, user, accessToken, signIn, signOut }),
    [status, user, accessToken, signIn, signOut],
  );

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession() {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error('useSession must be used within a SessionProvider');
  }
  return context;
}
