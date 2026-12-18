import { useQuery } from '@tanstack/react-query'

import { api, query } from './client'
import type { Region, TrendCategory, TrendDetail, TrendHistory, TrendsResponse } from './types'

export const CATEGORIES: TrendCategory[] = ['COLOR', 'MATERIAL', 'SILHOUETTE', 'PRODUCT', 'AESTHETIC']

export function useRegions() {
  return useQuery({
    queryKey: ['regions'],
    queryFn: () => api<Region[]>('/api/regions'),
    staleTime: 60 * 60 * 1000,
  })
}

export function useTopTrends(params: { region: string; category?: string; page?: number; size?: number }) {
  return useQuery({
    queryKey: ['trends', params],
    queryFn: () => api<TrendsResponse>(`/api/trends${query(params)}`),
  })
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
