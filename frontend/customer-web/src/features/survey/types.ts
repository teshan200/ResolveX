export const MAX_SURVEY_COMMENT = 300

export interface SurveyAnswers {
  /** Satisfaction with how the complaint was handled, 1 to 5 stars. */
  satisfaction: number
  /** Whether the guest says the issue was fully resolved. */
  fullyResolved: boolean
  /** How likely the guest is to visit again, 0 to 10. */
  visitAgain: number
  /** Optional comment for the branch manager. */
  comment: string
}
