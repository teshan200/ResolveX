import type { Answers, ContactAnswer } from '../features/forms/answers'
import type { PublicQr } from '../features/forms/types'
import { registerCase } from '../mocks/cases'
import { postForm, USE_MOCK_API } from './apiClient'
import type { FeedbackReceipt } from './feedbackService'

// Sends a guest's answers to feedback-service (which owns submissions); ticket-service then turns
// the complaint into a case and its id comes back so the guest can track it.
//
// Agreed shape, to confirm with the feedback-service owner (no submit endpoint exists yet):
//   POST /public/v1/qr/{code}/submissions            multipart/form-data, header Idempotency-Key
//     part "payload"      JSON { versionId, answers: [{ questionId, type, value }] }
//     part "file:<id>"    the photo for a photo question
//   201 -> { caseId: string }
//   404 code not available · 409 the form version changed · 429 too many submissions

interface SubmittedAnswer {
  questionId: string
  type: string
  value: unknown
}

function delay(ms = 800) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/** A random key sent with the request so a double tap or a retry cannot create two cases. */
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

function buildReceipt(qr: PublicQr, answers: Answers, caseId: string): FeedbackReceipt {
  const contact = findContact(qr, answers)
  return {
    caseId,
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
  const caseId = 'RX-1042'
  registerCase({ caseId, submittedAt: new Date().toISOString(), areas })
  return buildReceipt(qr, answers, caseId)
}

export async function submitResponse(
  qr: PublicQr,
  answers: Answers,
  idempotencyKey: string,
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
    new Blob([JSON.stringify({ versionId: qr.versionId, answers: submitted })], { type: 'application/json' }),
  )

  const result = await postForm<{ caseId: string }>(
    `/public/v1/qr/${encodeURIComponent(qr.code)}/submissions`,
    body,
    { 'Idempotency-Key': idempotencyKey },
  )
  return buildReceipt(qr, answers, result.caseId)
}
