/** 12-hour times in half-hour steps, for example "09:00 AM". */
export const timeOptions = Array.from({ length: 48 }, (_, i) => {
  const hour = Math.floor(i / 2)
  return `${String(hour % 12 === 0 ? 12 : hour % 12).padStart(2, '0')}:${i % 2 ? '30' : '00'} ${hour < 12 ? 'AM' : 'PM'}`
})

/** "04:00 PM" becomes "16:00". */
export function to24Hour(label: string): string {
  const [time, half] = label.split(' ')
  const [hour, minute] = time.split(':')
  return `${String((Number(hour) % 12) + (half === 'PM' ? 12 : 0)).padStart(2, '0')}:${minute}`
}

/** "16:00" becomes "04:00 PM", the form the time picker uses. */
export function pickerTime(value: string): string {
  const [hour, minute] = value.split(':').map(Number)
  return `${String(hour % 12 === 0 ? 12 : hour % 12).padStart(2, '0')}:${String(minute).padStart(2, '0')} ${hour < 12 ? 'AM' : 'PM'}`
}

/** "16:00" becomes "4:00 PM". */
export function timeLabel(value: string): string {
  const [hour, minute] = value.split(':').map(Number)
  return `${hour % 12 === 0 ? 12 : hour % 12}:${String(minute).padStart(2, '0')} ${hour < 12 ? 'AM' : 'PM'}`
}
