import type { SurveyAnswers } from '../features/survey/types'

// Mock implementation. Replace the body with a real call when the backend is ready.

function delay(ms = 800) {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

// POST /public/cases/{caseId}/survey
export async function submitSurvey(caseId: string, answers: SurveyAnswers): Promise<void> {
  await delay()
  console.info(`Mock: survey for ${caseId} sent to the branch manager`, answers)
}
