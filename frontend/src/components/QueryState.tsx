import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'

import { describeError } from '../lib/errors'
import { ErrorMessage } from './ErrorMessage'
import { Loading } from './Loading'

interface Props<T> {
  query: UseQueryResult<T>
  isEmpty?: (data: T) => boolean
  empty?: ReactNode
  children: (data: T) => ReactNode
}

/**
 * Loading, error and empty states for one query (requirements section 11). When only a background refresh fails,
 * the data already on screen stays, with a note above it.
 */
export function QueryState<T>({ query, isEmpty, empty, children }: Props<T>) {
  if (query.isPending) return <Loading />
  if (query.data === undefined) {
    return (
      <ErrorMessage
        message={query.error ? describeError(query.error) : 'Something went wrong'}
        onRetry={() => void query.refetch()}
      />
    )
  }
  return (
    <>
      {query.isError && (
        <ErrorMessage
          message={`Could not refresh, so this may be out of date. ${describeError(query.error)}`}
          onRetry={() => void query.refetch()}
        />
      )}
      {isEmpty?.(query.data) ? (
        <div className="py-8 text-center text-stone-500">{empty ?? 'Nothing here yet.'}</div>
      ) : (
        children(query.data)
      )}
    </>
  )
}
