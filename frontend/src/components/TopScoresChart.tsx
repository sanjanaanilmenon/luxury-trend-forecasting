import { Bar, BarChart, CartesianGrid, LabelList, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

import type { TrendSummary } from '../api/types'
import { titleCase } from '../lib/format'

const ROW_HEIGHT = 32
const AXIS_HEIGHT = 30

/** Scores of the top trends as bars on the fixed 0-100 scale. The list beside it carries the same values. */
export default function TopScoresChart({ trends }: { trends: TrendSummary[] }) {
  const data = trends.map((t) => ({ label: titleCase(t.label), score: t.score ?? 0 }))
  const height = data.length * ROW_HEIGHT + AXIS_HEIGHT
  return (
    <figure style={{ height }} className="w-full" aria-label="Bar chart of the highest trend scores">
      <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 500, height }}>
        <BarChart layout="vertical" data={data} margin={{ top: 0, right: 32, bottom: 0, left: 0 }}>
          <CartesianGrid stroke="#e7e5e4" horizontal={false} />
          <XAxis
            type="number"
            domain={[0, 100]}
            ticks={[0, 25, 50, 75, 100]}
            height={AXIS_HEIGHT}
            tick={{ fontSize: 12, fill: '#78716c' }}
            axisLine={false}
            tickLine={false}
          />
          <YAxis
            type="category"
            dataKey="label"
            width={120}
            interval={0}
            tick={{ fontSize: 12, fill: '#44403c' }}
            axisLine={{ stroke: '#d6d3d1' }}
            tickLine={false}
          />
          <Tooltip cursor={{ fill: '#f5f5f4' }} formatter={(value) => [Number(value).toFixed(1), 'Score']} />
          <Bar dataKey="score" fill="#1c1917" barSize={16} radius={[0, 4, 4, 0]} isAnimationActive={false}>
            <LabelList
              dataKey="score"
              position="right"
              fontSize={12}
              fill="#44403c"
              formatter={(value) => Number(value).toFixed(0)}
            />
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </figure>
  )
}
