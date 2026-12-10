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

export interface FormQuestion {
  id: string
  type: QuestionType
  text: string
  required: boolean
  /** Marks answers the AI may use to suggest a ticket category. Not shown to the guest. */
  aiHint: boolean
  /** Only for choice, dropdown and tiles. */
  options: string[]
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
