import { useMutation, useQuery } from '@tanstack/react-query'

import { api, apiBlob } from './client'
import { saveBlob } from '../lib/download'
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

/** Downloads a completed report as a PDF. Fetched rather than linked to, because the request needs the JWT. */
export function useExportReport() {
  return useMutation({
    mutationFn: async (report: Pick<ReportResponse, 'id' | 'region'>) => {
      const pdf = await apiBlob(`/api/reports/${report.id}/export`)
      saveBlob(pdf, `trend-report-${report.region}-${report.id}.pdf`)
    },
  })
}
