import { useRef, useState } from 'react'

import { MAX_COMPARE, useCompetitors, useRemoveCompetitor } from '../api/competitors'
import type { Competitor } from '../api/types'
import { AddCompetitorForm } from '../components/AddCompetitorForm'
import { CompetitorComparison } from '../components/CompetitorComparison'
import { QueryState } from '../components/QueryState'
import { describeError } from '../lib/errors'

// One color per comparison slot. Neighbouring colors stay distinguishable with color blindness; the lighter ones
// have low contrast on white, which is why the chart also comes with a legend, a tooltip and a table.
const SLOT_COLORS = ['#257de0', '#f47230', '#00b894', '#f2a600', '#ee7fac']

export default function CompetitorsPage() {
  const competitors = useCompetitors()
  return (
    <section className="space-y-4">
      <h1 className="font-serif text-2xl">Competitors</h1>
      <div className="grid items-start gap-4 lg:grid-cols-3">
        <AddCompetitorForm />
        <div className="min-w-0 space-y-4 lg:col-span-2">
          <QueryState
            query={competitors}
            isEmpty={(data) => data.items.length === 0}
            empty="You are not tracking any brands yet. Add one to follow its mentions."
          >
            {(data) => <TrackedBrands competitors={data.items} total={data.totalElements} />}
          </QueryState>
        </div>
      </div>
    </section>
  )
}

function TrackedBrands({ competitors, total }: { competitors: Competitor[]; total: number }) {
  // A brand keeps its slot, and so its color, until it is unticked: other brands coming or going never recolor it.
  const [picked, setPicked] = useState<(number | null)[]>(() => Array<null>(MAX_COMPARE).fill(null))
  const heading = useRef<HTMLHeadingElement>(null)

  // Brands that have been removed free their slot.
  const slots = picked.map((id) => competitors.find((c) => c.id === id) ?? null)
  const selected = slots.flatMap((competitor, i) => (competitor ? [{ competitor, color: SLOT_COLORS[i] }] : []))
  const full = selected.length === MAX_COMPARE

  function toggle(id: number) {
    const ids = slots.map((c) => c?.id ?? null)
    const slot = ids.includes(id) ? ids.indexOf(id) : ids.indexOf(null)
    if (slot === -1) return
    setPicked(ids.with(slot, ids[slot] === id ? null : id))
  }

  return (
    <>
      <section aria-labelledby="brands-heading" className="rounded-lg bg-white p-4 shadow-sm sm:p-5">
        <h2 id="brands-heading" ref={heading} tabIndex={-1} className="font-serif text-lg outline-none">
          Tracked brands
        </h2>
        <p className="text-sm text-stone-600" aria-live="polite">
          Select up to {MAX_COMPARE} brands to compare. {selected.length} selected.
          {full && ' Clear one to choose another.'}
        </p>
        <ul className="mt-2 divide-y divide-stone-100">
          {competitors.map((c) => {
            const color = selected.find((s) => s.competitor.id === c.id)?.color
            return (
              <BrandRow
                key={c.id}
                competitor={c}
                color={color}
                disabled={full && !color}
                onToggle={() => toggle(c.id)}
                onRemoved={() => heading.current?.focus()}
              />
            )
          })}
        </ul>
        {total > competitors.length && (
          <p className="mt-2 text-xs text-stone-500">
            Showing the first {competitors.length} of {total} brands.
          </p>
        )}
      </section>
      <CompetitorComparison selected={selected} />
    </>
  )
}

interface BrandRowProps {
  competitor: Competitor
  /** Set while the brand is selected. */
  color: string | undefined
  disabled: boolean
  onToggle: () => void
  onRemoved: () => void
}

function BrandRow({ competitor, color, disabled, onToggle, onRemoved }: BrandRowProps) {
  const { id, brandName, aliases } = competitor
  const [confirming, setConfirming] = useState(false)
  const removeButton = useRef<HTMLButtonElement>(null)
  const remove = useRemoveCompetitor()

  function cancel() {
    remove.reset()
    setConfirming(false)
    // The button exists again only after the next render.
    requestAnimationFrame(() => removeButton.current?.focus())
  }

  return (
    <li className="py-2">
      <div className="flex items-start gap-3">
        <label className="flex min-w-0 flex-1 items-start gap-3">
          <input
            type="checkbox"
            checked={color !== undefined}
            disabled={disabled}
            onChange={onToggle}
            aria-label={`Compare ${brandName}`}
            className="mt-1 size-4 shrink-0 accent-stone-900"
          />
          <span className="min-w-0 break-words">
            {brandName}
            {color && (
              <span aria-hidden className="ml-2 inline-block h-0.5 w-4 align-middle" style={{ backgroundColor: color }} />
            )}
            {aliases.length > 0 && (
              <span className="block text-xs text-stone-500">Also known as {aliases.join(', ')}</span>
            )}
          </span>
        </label>
        {!confirming && (
          <button
            ref={removeButton}
            type="button"
            onClick={() => setConfirming(true)}
            aria-label={`Remove ${brandName}`}
            className="shrink-0 text-sm text-stone-500 hover:text-stone-900"
          >
            Remove
          </button>
        )}
      </div>
      {confirming && (
        <div
          role="group"
          aria-label={`Confirm removing ${brandName}`}
          onKeyDown={(e) => {
            if (e.key === 'Escape' && !remove.isPending) cancel()
          }}
          className="mt-2 rounded-md bg-stone-100 p-3 text-sm"
        >
          <p>Stop tracking {brandName}? Its collected mentions are deleted too.</p>
          {remove.isError && (
            <p role="alert" className="mt-1 text-red-700">
              {describeError(remove.error)}
            </p>
          )}
          <div className="mt-2 flex gap-4">
            <button
              type="button"
              // A promise, because the row is gone by then and mutate's own callbacks only run while it is mounted.
              onClick={() => void remove.mutateAsync(id).then(onRemoved, () => {})}
              disabled={remove.isPending}
              className="font-medium text-red-700 underline disabled:opacity-50"
            >
              {remove.isPending ? 'Removing…' : 'Yes, remove'}
            </button>
            <button autoFocus type="button" onClick={cancel} disabled={remove.isPending} className="underline">
              Keep it
            </button>
          </div>
        </div>
      )}
    </li>
  )
}
