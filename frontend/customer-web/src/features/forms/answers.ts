import { z } from 'zod'
import { MAX_DESCRIPTION } from '../feedback/options'
import type { FormQuestion } from './types'

export interface ContactAnswer {
  name: string
  /** Phone number or email address. */
  contact: string
}

// One answer per question id. The shape depends on the question type:
// rating: stars (0 = not answered) · text, feedback, choice, dropdown: string · tiles: string[] · photo: File or null · contact: ContactAnswer
export type AnswerValue = number | string | string[] | File | null | ContactAnswer
export type Answers = Record<string, AnswerValue>
export type AnswerErrors = Record<string, string>

export const MAX_ANSWER_LENGTH = MAX_DESCRIPTION

export function initialAnswers(questions: FormQuestion[]): Answers {
  const answers: Answers = {}
  for (const question of questions) {
    switch (question.type) {
      case 'rating':
        answers[question.id] = 0
        break
      case 'tiles':
        answers[question.id] = []
        break
      case 'photo':
        answers[question.id] = null
        break
      case 'contact':
        answers[question.id] = { name: '', contact: '' }
        break
      case 'section':
        break
      default:
        answers[question.id] = ''
    }
  }
  return answers
}

const PHONE = /^\+?[\d\s()-]{7,20}$/

function isValidContact(value: string) {
  return z.email().safeParse(value).success || PHONE.test(value)
}

/** The error for one question, or null when its answer is fine. Optional questions may stay empty. */
export function validateAnswer(question: FormQuestion, value: AnswerValue | undefined): string | null {
  switch (question.type) {
    case 'rating':
      return question.required && !value ? 'Please choose a rating' : null

    case 'text':
    case 'feedback': {
      const text = typeof value === 'string' ? value.trim() : ''
      if (question.required && !text) return 'Please answer this question'
      if (text.length > MAX_ANSWER_LENGTH) return `Use ${MAX_ANSWER_LENGTH} characters or fewer`
      return null
    }

    case 'choice':
    case 'dropdown':
      return question.required && !value ? 'Please choose an option' : null

    case 'tiles':
      return question.required && (!Array.isArray(value) || value.length === 0)
        ? 'Select at least one option'
        : null

    case 'photo':
      // Type and size are checked when the file is picked.
      return question.required && !value ? 'Please add a photo' : null

    case 'contact': {
      const { name = '', contact = '' } = (value ?? {}) as Partial<ContactAnswer>
      const trimmed = contact.trim()
      if (question.required && !trimmed) return 'Please add a phone number or email'
      if (name.trim().length > 80) return 'Use 80 characters or fewer for the name'
      if (trimmed && !isValidContact(trimmed)) return 'Enter a valid phone number or email address'
      return null
    }

    default:
      return null
  }
}

export function validateAnswers(questions: FormQuestion[], answers: Answers): AnswerErrors {
  const errors: AnswerErrors = {}
  for (const question of questions) {
    const message = validateAnswer(question, answers[question.id])
    if (message) errors[question.id] = message
  }
  return errors
}
