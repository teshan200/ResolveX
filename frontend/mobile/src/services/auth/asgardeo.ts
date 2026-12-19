/**
 * Email and password sign-in with Asgardeo's app-native authentication API, the same flow as
 * admin-web (src/auth/nativeAuth.ts). Three requests, protected by PKCE:
 *   1. POST /oauth2/authorize (response_mode=direct) starts a flow and lists the sign-in options.
 *   2. POST /oauth2/authn sends the email and password for that flow.
 *   3. POST /oauth2/token swaps the returned code for tokens.
 * The access token is only for our backend, which validates it and decides who the caller is.
 */

import * as Crypto from 'expo-crypto';

import { authConfig } from '@/constants/auth';

export type AuthTokens = {
  accessToken: string;
  idToken: string | null;
  /** Milliseconds since the epoch. Slightly before the real expiry. */
  expiresAt: number;
};

/** A sign-in failure. The message is meant to be shown to the person signing in. */
export class AuthError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'AuthError';
  }
}

const UNREACHABLE = 'We couldn’t reach the sign-in service. Check your connection and try again.';
const UNSUPPORTED = 'This sign-in step is not supported yet. Please contact your branch manager.';
const BAD_CREDENTIALS = 'Incorrect email or password.';
const UNFINISHED = 'We could not finish signing you in. Please try again.';

const REQUEST_TIMEOUT_MS = 15000;
const EXPIRY_MARGIN_SECONDS = 30;
const DEFAULT_LIFETIME_SECONDS = 3600;

type FlowResponse = {
  flowId?: string;
  flowStatus?: string;
  nextStep?: { authenticators?: { authenticatorId: string; idp: string }[] };
  authData?: { code?: string };
};

type TokenResponse = {
  access_token?: string;
  id_token?: string;
  expires_in?: number;
};

async function post<T>(path: string, contentType: string, body: string): Promise<T> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
  try {
    const response = await fetch(`${authConfig.asgardeoBaseUrl}${path}`, {
      method: 'POST',
      headers: { Accept: 'application/json', 'Content-Type': contentType },
      body,
      // A cookie left from an earlier sign-in must not skip the password step.
      credentials: 'omit',
      signal: controller.signal,
    });
    return (await response.json()) as T;
  } catch {
    throw new AuthError(UNREACHABLE);
  } finally {
    clearTimeout(timeout);
  }
}

function postForm<T>(path: string, fields: Record<string, string>) {
  return post<T>(path, 'application/x-www-form-urlencoded', new URLSearchParams(fields).toString());
}

/** The PKCE secret: 96 hexadecimal characters, within the 43 to 128 that PKCE allows. */
function createVerifier() {
  return Array.from(Crypto.getRandomBytes(48), (byte) => byte.toString(16).padStart(2, '0')).join('');
}

/** The SHA-256 of the verifier, as base64url without padding. */
async function challengeFor(verifier: string) {
  const digest = await Crypto.digestStringAsync(Crypto.CryptoDigestAlgorithm.SHA256, verifier, {
    encoding: Crypto.CryptoEncoding.BASE64,
  });
  return digest.replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export async function signInWithPassword(email: string, password: string): Promise<AuthTokens> {
  const verifier = createVerifier();
  const flow = await postForm<FlowResponse>('/oauth2/authorize', {
    response_type: 'code',
    response_mode: 'direct',
    client_id: authConfig.clientId,
    redirect_uri: authConfig.redirectUri,
    scope: authConfig.scope,
    code_challenge: await challengeFor(verifier),
    code_challenge_method: 'S256',
  });

  const local = flow.nextStep?.authenticators?.find((option) => option.idp === 'LOCAL');
  if (!flow.flowId || !local) {
    throw new AuthError(UNSUPPORTED);
  }

  const result = await post<FlowResponse>(
    '/oauth2/authn',
    'application/json',
    JSON.stringify({
      flowId: flow.flowId,
      selectedAuthenticator: {
        authenticatorId: local.authenticatorId,
        params: { username: email.trim().toLowerCase(), password },
      },
    }),
  );

  // A wrong password is an HTTP 200 whose flowStatus says it failed.
  if (result.flowStatus === 'FAIL_INCOMPLETE') {
    throw new AuthError(BAD_CREDENTIALS);
  }
  if (result.flowStatus !== 'SUCCESS_COMPLETED' || !result.authData?.code) {
    throw new AuthError(UNSUPPORTED);
  }

  const tokens = await postForm<TokenResponse>('/oauth2/token', {
    grant_type: 'authorization_code',
    code: result.authData.code,
    redirect_uri: authConfig.redirectUri,
    client_id: authConfig.clientId,
    code_verifier: verifier,
  });
  if (!tokens.access_token) {
    throw new AuthError(UNFINISHED);
  }

  const lifetime = tokens.expires_in ?? DEFAULT_LIFETIME_SECONDS;
  return {
    accessToken: tokens.access_token,
    idToken: tokens.id_token ?? null,
    expiresAt: Date.now() + (lifetime - EXPIRY_MARGIN_SECONDS) * 1000,
  };
}
