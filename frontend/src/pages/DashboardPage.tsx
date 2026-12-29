import { lazy, Suspense } from 'react'
import { Link, useSearchParams } from 'react-router-dom'

import { CATEGORIES, useTopTrends } from '../api/trends'
import type { TrendsResponse, TrendSummary } from '../api/types'
import { ErrorBoundary } from '../components/ErrorBoundary'
import { Loading } from '../components/Loading'
import { QueryState } from '../components/QueryState'
import { RegionNotice } from '../components/RegionNotice'
import { RegionSelect } from '../components/RegionSelect'
import { formatCategory } from '../lib/format'

// Loaded on demand so the list shows without waiting for the charting library.
const TopScoresChart = lazy(() => import('../components/TopScoresChart'))

const CHART_SIZE = 10

/**
 * Top trends for a region and category, as a chart and a list. Region and category live in the URL so a view can
 * be shared or bookmarked.
 */
export function DashboardPage() {
  const [params, setParams] = useSearchParams()
  const region = (params.get('region') || 'US').toUpperCase()
  const category = params.get('category') ?? ''

  const { trends, pollingStopped, resumePolling } = useTopTrends({ region, category: category || undefined })

  function update(key: string, value: string) {
    const next = new URLSearchParams(params)
    if (value) next.set(key, value)
    else next.delete(key)
    setParams(next, { replace: true })
  }

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-end gap-4">
        <h1 className="mr-auto font-serif text-2xl">Top trends</h1>
        <RegionSelect allCountries value={region} onChange={(value) => update('region', value)} />
        <label className="text-sm">
          Category
          <select
            value={category}
            onChange={(e) => update('category', e.target.value)}
            className="ml-2 rounded-md border border-stone-300 bg-white px-2 py-1"
          >
            <option value="">All</option>
            {CATEGORIES.map((c) => (
              <option key={c} value={c}>
                {formatCategory(c)}
              </option>
            ))}
          </select>
        </label>
      </div>

      <QueryState query={trends}>
        {(data) => (
          <>
            {data.regionStatus && (
              <RegionNotice
                status={data.regionStatus}
                pollingStopped={pollingStopped}
                onCheckAgain={resumePolling}
              />
            )}
            <Trends data={data} region={region} category={category} />
          </>
        )}
      </QueryState>
    </section>
  )
}

function Trends({ data, region, category }: { data: TrendsResponse; region: string; category: string }) {
  const items = data.trends?.items ?? []
  if (items.length === 0) {
    // The region notice already explains why there is nothing to show.
    if (data.regionStatus && data.regionStatus.state !== 'READY') return null
    return (
      <p className="py-8 text-center text-stone-500">
        {category
          ? 'No trends in this category for this region yet.'
          : 'No trends for this region yet. Data appears after the next ingestion run.'}
      </p>
    )
  }

  const scored = items.filter((t) => t.score !== null).slice(0, CHART_SIZE)
  return (
    <>
      <div className="grid items-start gap-4 lg:grid-cols-2">
        {/* One bar compares nothing, so the chart needs at least two scored trends. */}
        {scored.length > 1 && (
          <section aria-labelledby="scores-heading" className="min-w-0 rounded-lg bg-white p-4 shadow-sm">
            <h2 id="scores-heading" className="mb-3 font-serif text-lg">
              Highest scores
            </h2>
            <ErrorBoundary message="The chart could not be loaded. The scores are in the list.">
              <Suspense fallback={<Loading />}>
                <TopScoresChart trends={scored} />
              </Suspense>
            </ErrorBoundary>
          </section>
        )}
        <TrendTable items={items} region={region} />
      </div>
      <div className="space-y-1 text-xs text-stone-500">
        <p>
          {data.source || 'Source: Google Trends'}
          {data.dataLastUpdated && ` · Data last updated ${new Date(data.dataLastUpdated).toLocaleString()}`}
        </p>
        <p>
          Scores run from 0 to 100 and compare terms within one region. They are not comparable across regions.
        </p>
      </div>
    </>
  )
}

function TrendTable({ items, region }: { items: TrendSummary[]; region: string }) {
  return (
    <table className="w-full overflow-hidden rounded-lg bg-white text-left text-sm shadow-sm">
      <caption className="sr-only">Top trends by score</caption>
      <thead className="bg-stone-100 text-stone-600">
        <tr>
          <th scope="col" className="px-4 py-2 font-medium">
            Trend
          </th>
          <th scope="col" className="px-4 py-2 font-medium">
            Category
          </th>
          <th scope="col" className="px-4 py-2 text-right font-medium">
            Score
          </th>
        </tr>
      </thead>
      <tbody>
        {items.map((t) => (
          <tr key={t.id} className="border-t border-stone-100">
            <td className="px-4 py-2 capitalize">
              <Link to={`/trends/${t.id}?region=${encodeURIComponent(region)}`} className="hover:underline">
                {t.label}
              </Link>
            </td>
            <td className="px-4 py-2 text-stone-500">{t.category?.toLowerCase()}</td>
            <td className="px-4 py-2 text-right tabular-nums">{t.score?.toFixed(1) ?? '–'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
