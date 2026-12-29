import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { api, query } from './client'
import type { Competitor, CompetitorActivity, CreateCompetitorRequest, PageResponse } from './types'

/** Limits set by the backend (CompetitorService and CreateCompetitorRequest). */
export const MAX_COMPARE = 5
export const MAX_ALIASES = 10
export const MAX_NAME_LENGTH = 200

/** Loads one page at the largest size the API allows, which is plenty for a personal watch list. */
export function useCompetitors() {
  return useQuery({
    queryKey: ['competitors'],
    queryFn: () => api<PageResponse<Competitor>>(`/api/competitors${query({ size: 100 })}`),
  })
}

export function useAddCompetitor() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: CreateCompetitorRequest) =>
      api<Competitor>('/api/competitors', { method: 'POST', body: JSON.stringify(request) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['competitors'] }),
  })
}

export function useRemoveCompetitor() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => api<void>(`/api/competitors/${id}`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['competitors'] }),
  })
}

/** Daily mentions for up to MAX_COMPARE brands. The previous chart stays up while a new selection loads. */
export function useCompareCompetitors(ids: number[], days: number) {
  const sorted = [...ids].sort((a, b) => a - b)
  return useQuery({
    queryKey: ['competitor-compare', sorted, days],
    queryFn: () => api<CompetitorActivity[]>(`/api/competitors/compare${query({ ids: sorted.join(','), days })}`),
    enabled: ids.length > 0,
    placeholderData: keepPreviousData,
  })
}
