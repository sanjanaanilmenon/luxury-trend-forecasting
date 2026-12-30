import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

import type { ScorePoint } from '../api/types'

/** Up to this many scores, each one gets a dot, so a short line still shows where its points are. */
const MAX_DOTS = 12

function formatDay(time: string | number, options: Intl.DateTimeFormatOptions = { dateStyle: 'medium' }) {
  return new Date(time).toLocaleDateString(undefined, options)
}

/** How a trend's score has moved, as a chart on the fixed 0-100 scale and as a table. */
export function ScoreHistory({ scores }: { scores: ScorePoint[] }) {
  if (scores.length < 2) {
    return (
      <p className="py-4 text-sm text-stone-500">
        {scores.length === 0
          ? 'No scores in the last 12 months. The history starts once this term has been scored in the region.'
          : `Scored once so far: ${scores[0].score.toFixed(1)} on ${formatDay(scores[0].scoredAt)}. The chart appears after the next score.`}
      </p>
    )
  }
  return (
    <>
      <ScoreChart scores={scores} />
      <details className="mt-2">
        <summary className="cursor-pointer text-sm text-stone-600">Show the scores as a table</summary>
        {/* Focusable so the keyboard can scroll it. */}
        <div role="region" aria-label="Score history table" tabIndex={0} className="mt-2 max-h-80 overflow-auto">
          <table className="w-full text-left text-sm">
            <thead className="text-stone-600">
              <tr>
                <th scope="col" className="py-1 pr-4 font-medium">
                  Scored
                </th>
                <th scope="col" className="px-2 py-1 text-right font-medium">
                  Score
                </th>
              </tr>
            </thead>
            <tbody>
              {scores.map((s) => (
                <tr key={s.scoredAt} className="border-t border-stone-100">
                  <th scope="row" className="py-1 pr-4 font-normal">
                    {formatDay(s.scoredAt)}
                  </th>
                  <td className="px-2 py-1 text-right tabular-nums">{s.score.toFixed(1)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </>
  )
}

function ScoreChart({ scores }: { scores: ScorePoint[] }) {
  // Placed by time rather than evenly, so weeks without a score show at their true width.
  const data = scores.map((s) => ({ time: Date.parse(s.scoredAt), score: s.score }))
  return (
    <figure className="h-60 w-full" aria-label="Trend score history chart">
      <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 600, height: 240 }}>
        <LineChart data={data} margin={{ top: 8, right: 16, bottom: 0, left: -16 }}>
          <CartesianGrid stroke="#e7e5e4" vertical={false} />
          <XAxis
            type="number"
            dataKey="time"
            domain={['dataMin', 'dataMax']}
            ticks={data.map((d) => d.time)}
            tickFormatter={(t: number) => formatDay(t, { month: 'short', day: 'numeric' })}
            tick={{ fontSize: 12, fill: '#78716c' }}
            minTickGap={24}
          />
          <YAxis domain={[0, 100]} ticks={[0, 25, 50, 75, 100]} tick={{ fontSize: 12, fill: '#78716c' }} />
          <Tooltip
            labelFormatter={(t) => `Scored ${formatDay(Number(t))}`}
            formatter={(value) => [Number(value).toFixed(1), 'Score']}
          />
          <Line
            dataKey="score"
            stroke="#1c1917"
            strokeWidth={2}
            dot={data.length <= MAX_DOTS && { r: 4, fill: '#1c1917', stroke: '#fff', strokeWidth: 2 }}
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </figure>
  )
}
