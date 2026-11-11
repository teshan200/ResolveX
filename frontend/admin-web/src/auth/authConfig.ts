// Asgardeo settings for the "ResolveX Web" application (OIDC with PKCE, app-native authentication).
// All values are public: the app is a public client with no secret. The backend validates every token.

export const authConfig = {
  baseUrl: import.meta.env.VITE_ASGARDEO_BASE_URL ?? 'https://api.asgardeo.io/t/org641gf',
  clientId: import.meta.env.VITE_ASGARDEO_CLIENT_ID ?? '86JnuJFzxkPySWc7CqgPBtiAp54a',
  // Where Asgardeo sends the browser back after a Google sign-in. Must be listed in the Asgardeo app.
  redirectUri: import.meta.env.VITE_ASGARDEO_REDIRECT_URL ?? `${window.location.origin}/auth/callback`,
  // Where Asgardeo sends the browser after logging out of a Google sign-in. Must be listed too.
  postLogoutUri: `${window.location.origin}/login`,
  scope: 'openid profile email',
}
