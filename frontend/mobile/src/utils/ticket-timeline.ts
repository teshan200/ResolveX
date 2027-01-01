/** "12:20 PM" today, "Jan 1, 12:20 PM" on another day. */
export function formatEventTime(at: string, now: number = Date.now()): string {
  const date = new Date(at);
  const time = date.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' });
  if (date.toDateString() === new Date(now).toDateString()) {
    return time;
  }
  return `${date.toLocaleDateString('en-US', { month: 'short', day: 'numeric' })}, ${time}`;
}

/** "5 min ago", "3 h ago" or "2 days ago". */
export function formatTimeAgo(at: string, now: number = Date.now()): string {
  const minutes = Math.max(1, Math.round((now - new Date(at).getTime()) / 60000));
  if (minutes < 60) {
    return `${minutes} min ago`;
  }
  const hours = Math.floor(minutes / 60);
  if (hours < 24) {
    return `${hours} h ago`;
  }
  const days = Math.floor(hours / 24);
  return `${days} ${days === 1 ? 'day' : 'days'} ago`;
}
