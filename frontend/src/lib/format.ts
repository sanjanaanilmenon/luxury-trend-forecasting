/** Formats an ISO date (yyyy-mm-dd) as e.g. "Jan 5, 2025". Uses UTC so the day never shifts by time zone. */
export function formatWeek(isoDate: string, options: Intl.DateTimeFormatOptions = { dateStyle: 'medium' }): string {
  return new Intl.DateTimeFormat(undefined, { ...options, timeZone: 'UTC' }).format(new Date(`${isoDate}T00:00:00Z`))
}

export function formatCategory(category: string): string {
  return category.charAt(0) + category.slice(1).toLowerCase()
}
