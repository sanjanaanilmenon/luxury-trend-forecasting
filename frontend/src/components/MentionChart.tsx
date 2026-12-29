import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
  type DotItemDotProps,
  type TooltipContentProps,
} from 'recharts'

import type { CompetitorActivity } from '../api/types'
import { formatDate } from '../lib/format'
import type { MentionRow } from '../lib/mentions'

export interface ChartBrand extends CompetitorActivity {
  color: string
}

/** Daily mentions, one line per brand, with a ringed dot on every spike. */
export function MentionChart({ brands, rows }: { brands: ChartBrand[]; rows: MentionRow[] }) {
  return (
    <figure aria-label={`Daily mentions of ${brands.map((b) => b.brandName).join(', ')}`}>
      <ul className="mb-2 flex flex-wrap gap-x-4 gap-y-1 text-sm text-stone-700">
        {brands.map((b) => (
          <li key={b.id} className="flex items-center gap-1.5 break-all">
            <span aria-hidden className="h-0.5 w-4 shrink-0" style={{ backgroundColor: b.color }} />
            {b.brandName}
          </li>
        ))}
        <li className="flex items-center gap-1.5 text-stone-500">
          <span aria-hidden className="size-3 shrink-0 rounded-full border-2 border-stone-500 p-0.5">
            <span className="block size-full rounded-full bg-stone-500" />
          </span>
          Unusual spike
        </li>
      </ul>
      <div className="h-72">
        <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 600, height: 288 }}>
          <LineChart data={rows} margin={{ top: 12, right: 12, bottom: 0, left: -16 }}>
            <CartesianGrid stroke="#e7e5e4" vertical={false} />
            <XAxis
              dataKey="date"
              tickFormatter={(d: string) => formatDate(d, { month: 'short', day: 'numeric' })}
              tick={{ fontSize: 12, fill: '#78716c' }}
              minTickGap={24}
            />
            <YAxis tick={{ fontSize: 12, fill: '#78716c' }} allowDecimals={false} />
            <Tooltip content={(props) => <MentionTooltip {...props} brands={brands} rows={rows} />} />
            {brands.map((b) => (
              <Line
                key={b.id}
                name={b.brandName}
                dataKey={(row: MentionRow) => row.points[b.id]?.mentionCount ?? null}
                stroke={b.color}
                strokeWidth={2}
                strokeLinecap="round"
                isAnimationActive={false}
                dot={({ key, ...dot }: DotItemDotProps) => (
                  <MentionDot key={key} cx={dot.cx} cy={dot.cy} index={dot.index} brand={b} rows={rows} />
                )}
              />
            ))}
          </LineChart>
        </ResponsiveContainer>
      </div>
    </figure>
  )
}

interface DotProps {
  cx?: number
  cy?: number
  index: number
  brand: ChartBrand
  rows: MentionRow[]
}

/** Marks spikes, and days with no neighbours, which would otherwise draw no line at all. */
function MentionDot({ cx, cy, index, brand, rows }: DotProps) {
  const point = rows[index]?.points[brand.id]
  if (!point || cx === undefined || cy === undefined) return null
  if (point.spike) {
    return (
      <g data-testid="spike-marker">
        <circle cx={cx} cy={cy} r={8} fill="#fff" stroke={brand.color} strokeWidth={2} />
        <circle cx={cx} cy={cy} r={4} fill={brand.color} />
      </g>
    )
  }
  const isolated = !rows[index - 1]?.points[brand.id] && !rows[index + 1]?.points[brand.id]
  return isolated ? <circle cx={cx} cy={cy} r={4} fill={brand.color} /> : null
}

type MentionTooltipProps = Pick<TooltipContentProps, 'active' | 'label'> & { brands: ChartBrand[]; rows: MentionRow[] }

function MentionTooltip({ active, label, brands, rows }: MentionTooltipProps) {
  const row = active ? rows.find((r) => r.date === label) : undefined
  if (!row) return null
  return (
    <div className="max-w-60 rounded-md border border-stone-200 bg-white p-2 text-xs shadow-sm">
      <p className="mb-1 text-stone-500">{formatDate(row.date)}</p>
      <ul className="space-y-0.5">
        {brands.map((b) => {
          const point = row.points[b.id]
          return (
            <li key={b.id} className="flex items-center gap-1.5">
              <span aria-hidden className="h-0.5 w-3 shrink-0" style={{ backgroundColor: b.color }} />
              <span className="font-semibold">{point ? point.mentionCount : 'No data'}</span>
              <span className="min-w-0 truncate text-stone-600">{b.brandName}</span>
              {point?.spike && <span className="font-medium">· spike</span>}
            </li>
          )
        })}
      </ul>
    </div>
  )
}
