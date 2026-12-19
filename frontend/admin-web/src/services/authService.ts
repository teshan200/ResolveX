// Password reset is still a mock. An invitation link (an employee choosing their first password) is real: it goes to
// tenant-service, which sets the password at Asgardeo.

import { postJson } from './api'

function delay(ms = 600) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

export async function requestPasswordReset(email: string): Promise<void> {
  await delay()
  console.info(`Mock: password reset link sent to ${email}`)
}

/** `inviteToken` is the token in an invitation link; without one this is the (mock) password reset. */
export async function resetPassword(password: string, inviteToken?: string | null): Promise<void> {
  if (inviteToken) {
    await postJson('/api/v1/invitations/accept', { token: inviteToken, password })
    return
  }
  void password
  await delay()
}
