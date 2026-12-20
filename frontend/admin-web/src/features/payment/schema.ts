import { z } from 'zod'

// PayHere asks for a billing address. Card details are entered on PayHere's own page.
export const billingSchema = z.object({
  address: z.string().trim().min(1, 'Enter your billing address').max(200),
  city: z.string().trim().min(1, 'Enter your city').max(80),
})

export type BillingFormValues = z.infer<typeof billingSchema>
