// Passwords are kept by Asgardeo; tenant-service sets them after checking the one-time token from an emailed link.

import { postJson } from './api'

export async function requestPasswordReset(email: string): Promise<void> {
  await postJson('/api/v1/password-resets', { email })
}

/** An invitation link carries `token` (a first password); a "forgot password" link carries `reset`. */
export async function resetPassword(
  password: string,
  inviteToken?: string | null,
  resetToken?: string | null,
): Promise<void> {
  if (inviteToken) {
    await postJson('/api/v1/invitations/accept', { token: inviteToken, password })
    return
  }
  await postJson('/api/v1/password-resets/confirm', { token: resetToken ?? '', password })
}
