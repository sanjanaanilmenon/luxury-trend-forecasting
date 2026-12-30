import Markdown, { type Components } from 'react-markdown'
import { Link, useParams } from 'react-router-dom'

import { isInProgress, useExportReport, useReport } from '../api/reports'
import type { Citation, ReportResponse } from '../api/types'
import { QueryState } from '../components/QueryState'
import { describeError } from '../lib/errors'

// Tailwind resets heading and list styles, so the report's markdown elements are styled here.
const markdownComponents: Components = {
  h1: ({ children }) => <h1 className="font-serif text-3xl">{children}</h1>,
  h2: ({ children }) => <h2 className="pt-2 font-serif text-xl">{children}</h2>,
  h3: ({ children }) => <h3 className="font-semibold">{children}</h3>,
  ul: ({ children }) => <ul className="list-disc space-y-1 pl-6">{children}</ul>,
  ol: ({ children }) => <ol className="list-decimal space-y-1 pl-6">{children}</ol>,
  a: ({ href, children }) => (
    <a href={href} target="_blank" rel="noreferrer noopener" className="underline">
      {children}
    </a>
  ),
}

export default function ReportPage() {
  const { id = '' } = useParams()
  const report = useReport(id)

  return (
    <div className="space-y-6">
      <Link to="/reports" className="block w-fit text-sm text-stone-500 hover:text-stone-900">
        ← New report
      </Link>
      <QueryState query={report}>{(r) => <ReportView report={r} />}</QueryState>
    </div>
  )
}

function ReportView({ report }: { report: ReportResponse }) {
  if (isInProgress(report.status)) {
    return (
      <div role="status" className="rounded-lg bg-white p-8 text-center text-stone-500 shadow-sm">
        <p>{report.status === 'PENDING' ? 'Your report is queued…' : 'Writing your report…'}</p>
        <p className="mt-1 text-sm">This page updates by itself. It usually takes less than a minute.</p>
      </div>
    )
  }
  if (report.status === 'FAILED') {
    return (
      <div role="alert" className="rounded-md border border-red-200 bg-red-50 p-4 text-red-800">
        <p className="font-medium">This report could not be generated.</p>
        {report.error && <p className="mt-1 text-sm">{report.error}</p>}
        <Link to="/reports" className="mt-2 inline-block text-sm font-medium underline">
          Start a new report
        </Link>
      </div>
    )
  }
  return (
    <article className="rounded-lg bg-white p-4 shadow-sm sm:p-6">
      <ExportButton report={report} />
      <div className="space-y-3 break-words">
        <Markdown components={markdownComponents}>{report.content ?? ''}</Markdown>
      </div>
      <Citations citations={report.citations ?? []} />
      {report.completedAt && (
        <p className="mt-6 text-xs text-stone-500">Generated {new Date(report.completedAt).toLocaleString()}</p>
      )}
    </article>
  )
}

function ExportButton({ report }: { report: ReportResponse }) {
  const exportReport = useExportReport()
  return (
    <div className="mb-4 flex flex-col items-end gap-2">
      <button
        type="button"
        onClick={() => exportReport.mutate(report)}
        disabled={exportReport.isPending}
        className="rounded-md border border-stone-300 px-3 py-1.5 text-sm hover:bg-stone-50 disabled:opacity-50"
      >
        {exportReport.isPending ? 'Preparing PDF…' : 'Download PDF'}
      </button>
      {exportReport.isError && (
        <p role="alert" className="text-sm text-red-700">
          The PDF could not be downloaded. {describeError(exportReport.error)}
        </p>
      )}
    </div>
  )
}

function Citations({ citations }: { citations: Citation[] }) {
  if (citations.length === 0) return null
  return (
    <section aria-labelledby="citations-heading" className="mt-6 border-t border-stone-100 pt-4">
      <h2 id="citations-heading" className="font-serif text-lg">
        Sources
      </h2>
      <ul className="mt-2 space-y-1 text-sm">
        {citations.map((c) => (
          <li key={c.index}>
            [{c.index}]{' '}
            <a href={c.url} target="_blank" rel="noreferrer noopener" className="hover:underline">
              {c.title}
            </a>
          </li>
        ))}
      </ul>
    </section>
  )
}
