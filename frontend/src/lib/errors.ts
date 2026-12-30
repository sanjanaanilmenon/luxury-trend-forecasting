import { ApiError } from '../api/client'

/**
 * The message to show for a failed action. For a rate limit (429) it also says when to try again: exactly when the
 * Retry-After header is readable, otherwise in general terms.
 */
export function describeError(error: Error): string {
  if (!(error instanceof ApiError) || error.status !== 429) return error.message
  const message = /[.!?]$/.test(error.message) ? error.message : `${error.message}.`
  if (error.retryAfterSeconds !== null) return `${message} You can try again in ${formatWait(error.retryAfterSeconds)}.`
  // The server's own text may already say when to retry.
  return /try again|wait|retry/i.test(message) ? message : `${message} Please wait a while before trying again.`
}

/** Rounds up, so the user is never told to come back too early. */
export function formatWait(seconds: number): string {
  if (seconds < 60) return plural(Math.max(1, seconds), 'second')
  if (seconds < 60 * 60) return plural(Math.ceil(seconds / 60), 'minute')
  return plural(Math.ceil(seconds / 3600), 'hour')
}

function plural(count: number, unit: string): string {
  return `${count} ${unit}${count === 1 ? '' : 's'}`
}
