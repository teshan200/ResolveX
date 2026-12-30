import { z } from 'zod'

export const trackCaseSchema = z.object({
  caseId: z
    .string()
    .trim()
    .min(1, 'Enter your tracking ID')
    // The same letters and digits feedback-service uses: no 0, O, 1 or I.
    .regex(/^RX-[A-HJ-NP-Z2-9]{8}$/i, 'Enter a tracking ID like RX-7K4M9Q2X'),
})

export type TrackCaseValues = z.infer<typeof trackCaseSchema>
