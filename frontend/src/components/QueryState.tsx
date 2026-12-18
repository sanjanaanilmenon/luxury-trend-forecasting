import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'

interface Props<T> {
  query: UseQueryResult<T>
  isEmpty?: (data: T) => boolean
  empty?: ReactNode
  children: (data: T) => ReactNode
}

/**
 * Loading, error and empty states for one query (requirements section 11). The loading text mentions a slow
 * start because a sleeping free-tier backend can take a while to wake.
 */
export function QueryState<T>({ query, isEmpty, empty, children }: Props<T>) {
  if (query.isPending) {
    return (
      <p role="status" className="py-8 text-center text-stone-500">
        Loading… the first request can take a little while if the server was asleep.
      </p>
    )
  }
  if (query.isError) {
    return (
      <div role="alert" className="rounded-md border border-red-200 bg-red-50 p-4 text-red-800">
        <p>{query.error.message}</p>
        <button type="button" onClick={() => query.refetch()} className="mt-2 text-sm font-medium underline">
          Try again
        </button>
      </div>
    )
  }
  if (isEmpty?.(query.data)) {
    return <div className="py-8 text-center text-stone-500">{empty ?? 'Nothing here yet.'}</div>
  }
  return <>{children(query.data)}</>
}
