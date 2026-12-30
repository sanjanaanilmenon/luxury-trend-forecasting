import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'

import { api, query } from './client'
import type { Country, Region, TrendCategory, TrendDetail, TrendHistory, TrendsResponse } from './types'

export const CATEGORIES: TrendCategory[] = ['COLOR', 'MATERIAL', 'SILHOUETTE', 'PRODUCT', 'AESTHETIC']

export const REGION_POLL_MS = 4000
/** Polling for an on-demand region gives up after this long; the user can then check again by hand. */
export const REGION_POLL_LIMIT_MS = 3 * 60 * 1000
/** How often an open dashboard picks up newly ingested data by itself. */
export const TRENDS_REFETCH_MS = 15 * 60 * 1000

export function useRegions() {
  return useQuery({
    queryKey: ['regions'],
    queryFn: () => api<Region[]>('/api/regions'),
    staleTime: 60 * 60 * 1000,
  })
}

/** Every country that can be pulled on demand, for picking a region outside the presets. */
export function useCountries(enabled: boolean) {
  return useQuery({
    queryKey: ['countries'],
    queryFn: () => api<Country[]>('/api/regions/countries'),
    staleTime: Infinity,
    enabled,
  })
}

/**
 * Top trends, refreshed automatically. While the backend is still fetching the region this polls every few seconds
 * until the region is ready or REGION_POLL_LIMIT_MS has passed.
 */
export function useTopTrends(params: { region: string; category?: string; page?: number; size?: number }) {
  const { region } = params
  const queryClient = useQueryClient()
  const [stoppedRegion, setStoppedRegion] = useState<string | null>(null)
  const pollingStopped = stoppedRegion === region

  const trends = useQuery({
    queryKey: ['trends', params],
    queryFn: () => api<TrendsResponse>(`/api/trends${query(params)}`),
    refetchInterval: ({ state }) => {
      if (state.data?.regionStatus?.state !== 'FETCHING') return TRENDS_REFETCH_MS
      return pollingStopped ? false : REGION_POLL_MS
    },
  })

  const fetching = trends.data?.regionStatus?.state === 'FETCHING'
  useEffect(() => {
    if (!fetching || pollingStopped) return
    const timer = setTimeout(() => setStoppedRegion(region), REGION_POLL_LIMIT_MS)
    return () => clearTimeout(timer)
  }, [fetching, pollingStopped, region])

  // A region that has just been fetched is now offered wherever only regions with data are listed.
  const fetchedRegion = useRef<string | null>(null)
  useEffect(() => {
    if (fetching) {
      fetchedRegion.current = region
    } else if (trends.data && fetchedRegion.current === region) {
      fetchedRegion.current = null
      void queryClient.invalidateQueries({ queryKey: ['regions'] })
    }
  }, [fetching, region, trends.data, queryClient])

  function resumePolling() {
    setStoppedRegion(null)
    void trends.refetch()
  }

  return { trends, pollingStopped, resumePolling }
}

export function useTrendDetail(id: number, region: string) {
  return useQuery({
    queryKey: ['trend', id, region],
    queryFn: () => api<TrendDetail>(`/api/trends/${id}${query({ region })}`),
  })
}

export function useTrendHistory(id: number, region: string, weeks = 52) {
  return useQuery({
    queryKey: ['trend-history', id, region, weeks],
    queryFn: () => api<TrendHistory>(`/api/trends/${id}/history${query({ region, weeks })}`),
  })
}
