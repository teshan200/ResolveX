import type { PublicQr } from '../features/forms/types'
import { mockPublicQr } from '../mocks/publicQr'
import { ApiError, getJson, USE_MOCK_API } from './apiClient'

function delay(ms = 500) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

// Mock: two special codes let you see the error screens without a backend.
async function mockGetPublicQr(code: string): Promise<PublicQr> {
  await delay()
  if (code === 'invalid') throw new ApiError(404, 'This QR code is not available')
  if (code === 'limited') throw new ApiError(429, 'Too many submissions')
  return mockPublicQr(code)
}

// GET /public/v1/qr/{code}. 404 means unknown, disabled, or tied to an unpublished form; 429 means rate limited.
export async function getPublicQr(code: string): Promise<PublicQr> {
  if (USE_MOCK_API) return mockGetPublicQr(code)
  const qr = await getJson<PublicQr>(`/public/v1/qr/${encodeURIComponent(code)}`)
  // The server's own "code" is the readable id on the printed QR (like QR-COL-0001). Submitting needs the public
  // code from the scanned address, which is what was asked for.
  return { ...qr, code }
}
