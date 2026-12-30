import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'

import { useCreateReport } from '../api/reports'
import { SlowServerHint } from '../components/Loading'
import { RegionSelect } from '../components/RegionSelect'
import { describeError } from '../lib/errors'

/** Starts a report, then opens it. The API has no endpoint for listing past reports yet. */
export function ReportsPage() {
  const [region, setRegion] = useState('US')
  const navigate = useNavigate()
  const create = useCreateReport()

  function generate() {
    create.mutate(region, { onSuccess: (report) => navigate(`/reports/${report.id}`) })
  }

  return (
    <section className="space-y-4">
      <h1 className="font-serif text-2xl">Trend reports</h1>
      <div className="space-y-4 rounded-lg bg-white p-5 shadow-sm">
        <p className="text-sm text-stone-600">Generate a report on the highest-scoring trends in a region.</p>
        <div className="flex flex-wrap items-center gap-4">
          <RegionSelect value={region} onChange={setRegion} />
          <button
            type="button"
            onClick={generate}
            disabled={create.isPending}
            className="rounded-md bg-stone-900 px-4 py-2 text-sm text-white disabled:opacity-50"
          >
            {create.isPending ? 'Starting…' : 'Generate report'}
          </button>
        </div>
        <p className="text-xs text-stone-500">
          To report on a country that is not listed, open it on the{' '}
          <Link to="/" className="underline">
            dashboard
          </Link>{' '}
          first so its data is fetched.
        </p>
        {create.isPending && <SlowServerHint />}
        {create.isError && (
          <p role="alert" className="text-sm text-red-700">
            {describeError(create.error)}
          </p>
        )}
      </div>
    </section>
  )
}
