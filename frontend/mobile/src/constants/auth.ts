// Sign-in settings. All of these are public values: the app is a public client with no secret,
// and EXPO_PUBLIC_ variables are readable inside the built app. Override them in .env
// (see .env.example). Each one must be read as `process.env.EXPO_PUBLIC_NAME` to be inlined.

export const authConfig = {
  /** The Asgardeo organisation that holds staff accounts. */
  asgardeoBaseUrl:
    process.env.EXPO_PUBLIC_ASGARDEO_BASE_URL ?? 'https://api.asgardeo.io/t/org641gf',
  /** The "ResolveX Web" application, shared with admin-web. The backend accepts its tokens. */
  clientId: process.env.EXPO_PUBLIC_ASGARDEO_CLIENT_ID ?? '86JnuJFzxkPySWc7CqgPBtiAp54a',
  /**
   * Must be one of the redirect URLs listed in that application. App-native sign-in returns the
   * code in the response, so nothing is opened at this address.
   */
  redirectUri:
    process.env.EXPO_PUBLIC_ASGARDEO_REDIRECT_URL ?? 'http://localhost:5174/auth/callback',
  scope: 'openid profile email',
};

export const apiConfig = {
  /**
   * tenant-service. "localhost" only works on the computer running it: use 10.0.2.2 from an
   * Android emulator, or the computer's network IP from a phone.
   */
  tenantServiceUrl: process.env.EXPO_PUBLIC_API_URL ?? 'http://localhost:8081',
  /** org-service (employees and breaks). Same host as above, on its own port. */
  orgServiceUrl: process.env.EXPO_PUBLIC_ORG_API_URL ?? 'http://localhost:8082',
  /** ticket-service (the staff member's own tickets). Same host as above, on its own port. */
  ticketServiceUrl: process.env.EXPO_PUBLIC_TICKET_API_URL ?? 'http://localhost:8084',
};
