import { CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

import type { InterestPoint } from '../api/types'
import { formatDate } from '../lib/format'

/**
 * Weekly search interest after anchor rescaling. The dashed line at 100 is the anchor term's average week, so
 * values are comparable across terms and requests.
 */
export function InterestChart({ points }: { points: InterestPoint[] }) {
  const data = points.map((p) => ({ week: p.weekStart, interest: Math.round(p.interest * 10) / 10 }))
  return (
    <figure className="h-72 w-full" aria-label="Weekly search interest chart">
      <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 600, height: 288 }}>
        <LineChart data={data} margin={{ top: 8, right: 16, bottom: 0, left: -16 }}>
          <CartesianGrid stroke="#e7e5e4" vertical={false} />
          <XAxis
            dataKey="week"
            tickFormatter={(w: string) => formatDate(w, { month: 'short', day: 'numeric' })}
            tick={{ fontSize: 12, fill: '#78716c' }}
            minTickGap={24}
          />
          <YAxis tick={{ fontSize: 12, fill: '#78716c' }} allowDecimals={false} />
          <ReferenceLine
            y={100}
            stroke="#a8a29e"
            strokeDasharray="4 4"
            label={{ value: 'anchor avg', position: 'insideTopRight', fontSize: 11, fill: '#a8a29e' }}
          />
          <Tooltip
            labelFormatter={(w) => `Week of ${formatDate(String(w))}`}
            formatter={(value) => [value, 'Interest']}
          />
          <Line type="monotone" dataKey="interest" stroke="#1c1917" strokeWidth={2} dot={false} isAnimationActive={false} />
        </LineChart>
      </ResponsiveContainer>
    </figure>
  )
}
