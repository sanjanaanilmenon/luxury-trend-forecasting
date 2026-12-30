import { useState } from 'react'

import { useCompareCompetitors } from '../api/competitors'
import type { Competitor } from '../api/types'
import { formatDate } from '../lib/format'
import { listSpikes, mentionRows, type MentionRow, type Spike } from '../lib/mentions'
import { Loading } from './Loading'
import { MentionChart, type ChartBrand } from './MentionChart'
import { QueryState } from './QueryState'

const PERIODS = [
  { days: 7, label: 'Last 7 days' },
  { days: 30, label: 'Last 30 days' },
  { days: 90, label: 'Last 90 days' },
  { days: 180, label: 'Last 6 months' },
  { days: 365, label: 'Last 12 months' },
]

const SPIKES_SHOWN = 10

/** A brand picked for comparison, with the color it keeps for as long as it stays picked. */
export interface SelectedBrand {
  competitor: Competitor
  color: string
}

export function CompetitorComparison({ selected }: { selected: SelectedBrand[] }) {
  const [days, setDays] = useState(90)
  const comparison = useCompareCompetitors(
    selected.map((s) => s.competitor.id),
    days,
  )

  return (
    <section aria-labelledby="compare-heading" className="min-w-0 rounded-lg bg-white p-4 shadow-sm sm:p-5">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h2 id="compare-heading" className="font-serif text-lg">
          Daily mentions
        </h2>
        <label className="text-sm">
          Period
          <select
            value={days}
            onChange={(e) => setDays(Number(e.target.value))}
            className="ml-2 rounded-md border border-stone-300 bg-white px-2 py-1"
          >
            {PERIODS.map((p) => (
              <option key={p.days} value={p.days}>
                {p.label}
              </option>
            ))}
          </select>
        </label>
      </div>

      {selected.length === 0 ? (
        <p className="py-8 text-center text-stone-500">Select a brand to see its mentions, or several to compare them.</p>
      ) : (
        <QueryState query={comparison}>
          {(activities) => {
            // In selection order. While a new selection loads, the previous result may lack some of the brands.
            const brands = selected.flatMap(({ competitor, color }) => {
              const activity = activities.find((a) => a.id === competitor.id)
              return activity ? [{ ...activity, color }] : []
            })
            if (brands.length === 0) return <Loading />
            return (
              <div className={comparison.isPlaceholderData ? 'opacity-50' : undefined}>
                <Comparison brands={brands} />
              </div>
            )
          }}
        </QueryState>
      )}
    </section>
  )
}

function Comparison({ brands }: { brands: ChartBrand[] }) {
  const withData = brands.filter((b) => b.activity.length > 0)
  const withoutData = brands.filter((b) => b.activity.length === 0)
  const rows = mentionRows(withData)
  return (
    <div className="space-y-5">
      {withoutData.length > 0 && (
        <p role="status" className="rounded-md bg-stone-100 p-3 text-sm text-stone-700">
          No mentions collected in this period for {withoutData.map((b) => b.brandName).join(', ')}. Mentions are
          collected every few hours, so a newly added brand shows up after the next collection.
        </p>
      )}
      {withData.length > 0 && (
        <>
          <MentionChart brands={withData} rows={rows} />
          <Spikes spikes={listSpikes(withData)} />
          <MentionTable brands={withData} rows={rows} />
        </>
      )}
    </div>
  )
}

function Spikes({ spikes }: { spikes: Spike[] }) {
  const [showAll, setShowAll] = useState(false)
  const shown = showAll ? spikes : spikes.slice(0, SPIKES_SHOWN)
  return (
    <section aria-labelledby="spikes-heading">
      <h3 id="spikes-heading" className="font-medium">
        Unusual spikes
      </h3>
      <p className="text-xs text-stone-500">
        Days when a brand was mentioned far more than in the four weeks before (2 or more standard deviations above
        average).
      </p>
      {spikes.length === 0 ? (
        <p className="mt-2 text-sm text-stone-600">No spikes in this period.</p>
      ) : (
        <ul className="mt-2 space-y-1 text-sm">
          {shown.map((s) => (
            <li key={`${s.brandId}-${s.date}`}>
              <span className="font-medium">{s.brandName}</span>, {formatDate(s.date)}: {s.mentionCount}{' '}
              {s.mentionCount === 1 ? 'mention' : 'mentions'}
              {s.zScore !== null && ` (${s.zScore.toFixed(1)} standard deviations above average)`}
            </li>
          ))}
        </ul>
      )}
      {spikes.length > SPIKES_SHOWN && (
        <button type="button" onClick={() => setShowAll(!showAll)} className="mt-2 text-sm font-medium underline">
          {showAll ? 'Show fewer' : `Show all ${spikes.length} spikes`}
        </button>
      )}
    </section>
  )
}

function MentionTable({ brands, rows }: { brands: ChartBrand[]; rows: MentionRow[] }) {
  return (
    <details>
      <summary className="cursor-pointer text-sm text-stone-600">Show the numbers as a table</summary>
      {/* Focusable so the keyboard can scroll it. */}
      <div role="region" aria-label="Daily mentions table" tabIndex={0} className="mt-2 max-h-80 overflow-auto">
        <table className="w-full text-left text-sm">
          <thead className="text-stone-600">
            <tr>
              <th scope="col" className="py-1 pr-4 font-medium">
                Date
              </th>
              {brands.map((b) => (
                <th key={b.id} scope="col" className="px-2 py-1 text-right font-medium">
                  {b.brandName}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.date} className="border-t border-stone-100">
                <th scope="row" className="whitespace-nowrap py-1 pr-4 font-normal">
                  {formatDate(row.date)}
                </th>
                {brands.map((b) => {
                  const point = row.points[b.id]
                  return (
                    <td key={b.id} className="px-2 py-1 text-right tabular-nums">
                      {point ? point.mentionCount : '–'}
                      {point?.spike && ' (spike)'}
                    </td>
                  )
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  )
}
