import { useMutation, useQuery } from '@tanstack/react-query'

import { api } from './client'
import type { ReportCreated, ReportResponse, ReportStatus } from './types'

export const REPORT_POLL_MS = 2000

export function isInProgress(status: ReportStatus): boolean {
  return status === 'PENDING' || status === 'RUNNING'
}

/** Starts a report job. The backend answers at once with the report's id and builds it in the background. */
export function useCreateReport() {
  return useMutation({
    mutationFn: (region: string) =>
      api<ReportCreated>('/api/reports', { method: 'POST', body: JSON.stringify({ region }) }),
  })
}

/** Loads one report and polls it until the job has completed or failed. */
export function useReport(id: string) {
  return useQuery({
    queryKey: ['report', id],
    queryFn: () => api<ReportResponse>(`/api/reports/${encodeURIComponent(id)}`),
    refetchInterval: ({ state }) => (state.data && isInProgress(state.data.status) ? REPORT_POLL_MS : false),
  })
}
