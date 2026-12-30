import type { Answers, ContactAnswer } from '../features/forms/answers'
import type { FormProtection, PublicQr } from '../features/forms/types'
import { registerCase } from '../mocks/cases'
import { postForm, USE_MOCK_API } from './apiClient'
import type { FeedbackReceipt } from './feedbackService'

// Sends a guest's answers to feedback-service, which saves them and answers with a tracking ID.
//
//   POST /public/v1/qr/{code}/submissions            multipart/form-data, header Idempotency-Key
//     part "payload"      JSON { versionId, answers: [{ questionId, type, value }], website, fillMillis, captchaToken }
//     part "file:<id>"    the photo for a photo question (JPG or PNG, up to 10 MB)
//   201 -> { trackingId: "RX-XXXXXXXX" }, or {} when the feedback is praise
//   400 an answer or photo to fix · 404 code not available · 409 the form version changed
//   413 photo too large · 429 too many requests · 503 the bot check or photo storage is unavailable

interface SubmittedAnswer {
  questionId: string
  type: string
  value: unknown
}

function delay(ms = 800) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/** A random key sent with the request so a double tap or a retry cannot save two submissions. */
export function newIdempotencyKey(): string {
  // randomUUID only exists on secure pages (https or localhost), not on a phone opening http://<laptop-ip>.
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function isEmpty(value: unknown): boolean {
  if (value === null || value === undefined || value === '' || value === 0) return true
  if (Array.isArray(value)) return value.length === 0
  if (typeof value === 'object' && !(value instanceof File)) {
    return Object.values(value).every((part) => typeof part === 'string' && part.trim() === '')
  }
  return false
}

/** The contact answer, if the guest filled one in, used for the success screen and email updates. */
function findContact(qr: PublicQr, answers: Answers): ContactAnswer | null {
  for (const question of qr.questions) {
    if (question.type !== 'contact') continue
    const value = answers[question.id] as ContactAnswer | undefined
    if (value && (value.name.trim() || value.contact.trim())) return value
  }
  return null
}

function buildReceipt(qr: PublicQr, answers: Answers, trackingId: string | null): FeedbackReceipt {
  const contact = findContact(qr, answers)
  return {
    trackingId,
    branch: qr.branch,
    table: null,
    name: contact?.name.trim() || null,
    email: contact?.contact.includes('@') ? contact.contact.trim() : null,
  }
}

// Mock: remembers the case so the tracking screens can show it, like the earlier mock did.
async function mockSubmit(qr: PublicQr, answers: Answers): Promise<FeedbackReceipt> {
  await delay()
  const areas = qr.questions
    .filter((question) => question.type === 'tiles')
    .flatMap((question) => (answers[question.id] as string[] | undefined) ?? [])

  // Fixed so the tracking screens use the same demo case.
  const trackingId = 'RX-DEMA2345'
  registerCase({ caseId: trackingId, submittedAt: new Date().toISOString(), areas })
  return buildReceipt(qr, answers, trackingId)
}

export async function submitResponse(
  qr: PublicQr,
  answers: Answers,
  idempotencyKey: string,
  protection: FormProtection,
): Promise<FeedbackReceipt> {
  if (USE_MOCK_API) return mockSubmit(qr, answers)

  const body = new FormData()
  const submitted: SubmittedAnswer[] = []

  for (const question of qr.questions) {
    if (question.type === 'section') continue
    const value = answers[question.id]
    // Unanswered optional questions are left out.
    if (isEmpty(value)) continue

    if (value instanceof File) {
      body.append(`file:${question.id}`, value)
      submitted.push({ questionId: question.id, type: question.type, value: value.name })
    } else {
      submitted.push({ questionId: question.id, type: question.type, value })
    }
  }

  body.append(
    'payload',
    new Blob(
      [
        JSON.stringify({
          versionId: qr.versionId,
          answers: submitted,
          website: protection.website,
          fillMillis: protection.fillMillis,
          captchaToken: protection.captchaToken,
        }),
      ],
      { type: 'application/json' },
    ),
  )

  const result = await postForm<{ trackingId?: string }>(
    `/public/v1/qr/${encodeURIComponent(qr.code)}/submissions`,
    body,
    { 'Idempotency-Key': idempotencyKey },
  )
  return buildReceipt(qr, answers, result.trackingId ?? null)
}
