// Dates arrive as ISO strings without a time zone (e.g. 2026-12-18T10:42:00) or as plain dates (2026-12-18).

const date = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
const time = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit', hour12: false })

export const formatDate = (iso: string) => date.format(new Date(iso))

export const formatTime = (iso: string) => time.format(new Date(iso))

export const formatDateTime = (iso: string) => `${formatDate(iso)}, ${formatTime(iso)}`

export const formatLkr = (amount: number) => `LKR ${amount.toLocaleString('en-US')}`
