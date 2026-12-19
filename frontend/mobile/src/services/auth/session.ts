/**
 * Keeps a remembered sign-in in the device's encrypted store (Keychain / Keystore). Only the access
 * token and its expiry are saved: the account is asked about again on every restore. The web build
 * has no such store, so nothing is remembered there.
 */

import * as SecureStore from 'expo-secure-store';

import type { AuthTokens } from '@/services/auth/asgardeo';
import { accessProblem, fetchMe } from '@/services/auth/me';
import type { Me } from '@/types/auth';

const SESSION_KEY = 'resolvex.session';

type SavedSession = Pick<AuthTokens, 'accessToken' | 'expiresAt'>;

export type RestoredSession = { user: Me; accessToken: string; expiresAt: number };

/** Failing to save only means signing in again next time, so errors are not passed on. */
export async function saveSession({ accessToken, expiresAt }: AuthTokens): Promise<void> {
  try {
    if (await SecureStore.isAvailableAsync()) {
      const saved: SavedSession = { accessToken, expiresAt };
      await SecureStore.setItemAsync(SESSION_KEY, JSON.stringify(saved));
    }
  } catch {
    // Not remembered.
  }
}

export async function clearSession(): Promise<void> {
  try {
    if (await SecureStore.isAvailableAsync()) {
      await SecureStore.deleteItemAsync(SESSION_KEY);
    }
  } catch {
    // Nothing more can be done; an expired token is refused anyway.
  }
}

async function readSession(): Promise<SavedSession | null> {
  try {
    if (!(await SecureStore.isAvailableAsync())) {
      return null;
    }
    const raw = await SecureStore.getItemAsync(SESSION_KEY);
    return raw ? (JSON.parse(raw) as SavedSession) : null;
  } catch {
    return null;
  }
}

/** The remembered session, if its token is still valid and the account may still use the app. */
export async function restoreSession(): Promise<RestoredSession | null> {
  const saved = await readSession();
  if (!saved) {
    return null;
  }
  if (!(saved.expiresAt > Date.now())) {
    await clearSession();
    return null;
  }
  try {
    const user = await fetchMe(saved.accessToken);
    if (accessProblem(user)) {
      await clearSession();
      return null;
    }
    return { user, accessToken: saved.accessToken, expiresAt: saved.expiresAt };
  } catch {
    // The server could not be reached or refused the token. Keep it for the next start.
    return null;
  }
}
