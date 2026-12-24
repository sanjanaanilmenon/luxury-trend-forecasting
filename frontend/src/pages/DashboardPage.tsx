import { Link, useSearchParams } from 'react-router-dom'

import { CATEGORIES, useRegions, useTopTrends } from '../api/trends'
import { QueryState } from '../components/QueryState'

/**
 * Starter dashboard: top trends for a region and category. Region and category live in the URL so a view can be
 * shared or bookmarked. Charts and the trend detail page come next.
 */
export function DashboardPage() {
  const [params, setParams] = useSearchParams()
  const region = params.get('region') ?? 'US'
  const category = params.get('category') ?? ''

  const regions = useRegions()
  const trends = useTopTrends({ region, category: category || undefined })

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
        <label className="text-sm">
          Region
          <select
            value={region}
            onChange={(e) => update('region', e.target.value)}
            className="ml-2 rounded-md border border-stone-300 bg-white px-2 py-1"
          >
            {(regions.data ?? [{ code: 'US', name: 'United States' }]).map((r) => (
              <option key={r.code} value={r.code}>
                {r.name}
              </option>
            ))}
          </select>
        </label>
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
                {c.charAt(0) + c.slice(1).toLowerCase()}
              </option>
            ))}
          </select>
        </label>
      </div>

      <QueryState
        query={trends}
        isEmpty={(data) => (data.trends?.items ?? []).length === 0}
        empty="No trends for this region yet. Data appears after the next ingestion run."
      >
        {(data) => (
          <>
            <table className="w-full overflow-hidden rounded-lg bg-white text-left text-sm shadow-sm">
              <thead className="bg-stone-100 text-stone-600">
                <tr>
                  <th className="px-4 py-2 font-medium">Trend</th>
                  <th className="px-4 py-2 font-medium">Category</th>
                  <th className="px-4 py-2 text-right font-medium">Score</th>
                </tr>
              </thead>
              <tbody>
                {(data.trends?.items ?? []).map((t) => (
                  <tr key={t.id} className="border-t border-stone-100">
                    <td className="px-4 py-2 capitalize">
                      <Link to={`/trends/${t.id}?region=${region}`} className="hover:underline">
                        {t.label}
                      </Link>
                    </td>
                    <td className="px-4 py-2 text-stone-500">{t.category?.toLowerCase()}</td>
                    <td className="px-4 py-2 text-right tabular-nums">{t.score?.toFixed(1) ?? '–'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <p className="text-xs text-stone-500">
              {data.source}
              {data.dataLastUpdated && ` · Data last updated ${new Date(data.dataLastUpdated).toLocaleString()}`}
            </p>
          </>
        )}
      </QueryState>
    </section>
  )
}
