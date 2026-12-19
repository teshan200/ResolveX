import type { PublicQr } from '../features/forms/types'

// Sample of what GET /public/v1/qr/{code} returns, covering every question type.
export function mockPublicQr(code: string): PublicQr {
  return {
    code,
    branch: 'Colombo Branch',
    formId: 'mock-form-1',
    versionId: 'mock-version-3',
    version: 3,
    name: 'Dine-in feedback',
    questions: [
      { id: 'q1', type: 'rating', text: 'How was your overall experience?', required: true, options: [] },
      { id: 'q2', type: 'tiles', text: 'What went wrong?', required: false, options: ['Food', 'Service', 'Cleanliness', 'Wait time', 'Other'] },
      { id: 'q3', type: 'choice', text: 'Did you speak to a staff member?', required: false, options: ['Yes', 'No'] },
      { id: 'q4', type: 'dropdown', text: 'Which meal did you have?', required: false, options: ['Breakfast', 'Lunch', 'Dinner'] },
      { id: 'q5', type: 'section', text: 'Tell us more', required: false, options: [] },
      { id: 'q6', type: 'text', text: 'Describe what happened', required: true, options: [] },
      { id: 'q7', type: 'photo', text: 'Add a photo', required: false, options: [] },
      { id: 'q8', type: 'contact', text: 'How can we reach you?', required: false, options: [] },
    ],
  }
}
