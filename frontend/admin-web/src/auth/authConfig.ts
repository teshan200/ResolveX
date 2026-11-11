// Asgardeo sign-in settings (OIDC with PKCE). All values are public: the SPA has no client secret.
// The access token is validated by the backend, never trusted here.

export const authConfig = {
  baseUrl: import.meta.env.VITE_ASGARDEO_BASE_URL ?? 'https://api.asgardeo.io/t/org641gf',
  clientId: import.meta.env.VITE_ASGARDEO_CLIENT_ID ?? 'fj7BWNnOZdyxilWlSF16rxAdfQca',
  afterSignInUrl: import.meta.env.VITE_ASGARDEO_REDIRECT_URL ?? `${window.location.origin}/auth/callback`,
  afterSignOutUrl: `${window.location.origin}/login`,
  scopes: ['openid', 'profile', 'email'],
}
