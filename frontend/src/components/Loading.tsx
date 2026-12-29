import { useEffect, useState } from 'react'

/** How long a request may take before we explain that the server may be waking up. */
export const SLOW_AFTER_MS = 3000

/** Render this only while something is loading: it stays silent at first, then explains the wait. */
export function SlowServerHint() {
  const [slow, setSlow] = useState(false)
  useEffect(() => {
    const timer = setTimeout(() => setSlow(true), SLOW_AFTER_MS)
    return () => clearTimeout(timer)
  }, [])
  return (
    <span role="status" className="block text-sm text-stone-500">
      {slow && 'This is taking longer than usual. The server sleeps when idle and can take a minute or two to wake up.'}
    </span>
  )
}

export function Loading() {
  return (
    <div className="py-8 text-center text-stone-500">
      <p role="status">Loading…</p>
      <SlowServerHint />
    </div>
  )
}
