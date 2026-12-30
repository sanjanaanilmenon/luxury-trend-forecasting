import type { RegionStatus } from '../api/types'

interface Props {
  status: RegionStatus
  pollingStopped: boolean
  onCheckAgain: () => void
}

/** Explains why a region outside the presets has no trends yet, shows only some of them, or could not be updated completely. */
export function RegionNotice({ status, pollingStopped, onCheckAgain }: Props) {
  if (status.state === 'FETCHING') {
    return (
      <div className="rounded-lg bg-white p-5 text-center text-stone-600 shadow-sm">
        <div role="status">
          <p className="font-medium">
            {pollingStopped ? 'Still fetching this region' : 'Fetching this region…'}
          </p>
          <p className="mt-1 text-sm">
            {status.message ?? 'The first request for a country can take a few minutes.'}{' '}
            {pollingStopped ? 'This is taking longer than expected.' : 'This page updates by itself.'}
          </p>
        </div>
        {pollingStopped && (
          <button type="button" onClick={onCheckAgain} className="mt-2 text-sm font-medium underline">
            Check again
          </button>
        )}
      </div>
    )
  }
  if (status.state === 'UNAVAILABLE') {
    return (
      <p role="status" className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
        {status.message ?? 'This region is unavailable right now. Please try again later.'}
      </p>
    )
  }
  return (
    <>
      {status.message && (
        <p role="status" className="rounded-md border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
          {status.message}
        </p>
      )}
      {status.termLimit != null && (
        <p className="text-sm text-stone-600">Showing top {status.termLimit} terms for this region</p>
      )}
    </>
  )
}
