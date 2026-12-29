// What feedback-service sends for GET /public/v1/qr/{code}: the branch and the live form version.

export type QuestionType =
  | 'rating'
  | 'text'
  | 'choice'
  | 'dropdown'
  | 'tiles'
  | 'photo'
  | 'contact'
  | 'section'
  /** The free-text question every form has. Answered like 'text'. */
  | 'feedback'

export interface FormQuestion {
  id: string
  type: QuestionType
  text: string
  required: boolean
  /** Marks answers the AI may use to suggest a ticket category. Not shown to the guest. */
  /** Only for choice, dropdown and tiles. */
  options: string[]
}

/**
 * What the form adds to a submission so the server can tell a person from a script. Neither is shown to the guest.
 * - website: a field hidden on the page; a person never fills it, a script that fills every field does.
 * - fillMillis: how long the form was open before it was sent.
 * - captchaToken: the one-time answer of the "I am not a robot" check; absent when no check is set up.
 */
export interface FormProtection {
  website: string
  fillMillis: number
  captchaToken?: string
}

export interface PublicQr {
  /** The public code from the scanned address, /f/<code>. */
  code: string
  /** Branch name, for the header. */
  branch: string
  formId: string
  /** The exact version the guest sees, so a response points at the questions it answered. */
  versionId: string
  version: number
  name: string
  questions: FormQuestion[]
}
