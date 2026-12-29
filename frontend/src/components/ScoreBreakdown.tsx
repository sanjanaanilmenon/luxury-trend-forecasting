import type { ScoreView } from '../api/types'
import { explainScore } from '../lib/score'

export function ScoreBreakdown({ score }: { score: ScoreView }) {
  const { parts, spikeDiscounted } = explainScore(score.components)
  return (
    <section aria-labelledby="score-heading" className="rounded-lg bg-white p-5 shadow-sm">
      <div className="flex items-baseline justify-between">
        <h2 id="score-heading" className="font-serif text-lg">
          Trend score
        </h2>
        <p className="text-xs text-stone-500">Scored {new Date(score.scoredAt).toLocaleDateString()}</p>
      </div>
      <p className="mt-1 text-4xl tabular-nums" data-testid="score-total">
        {score.score.toFixed(1)}
        <span className="text-base text-stone-400"> / 100</span>
      </p>

      <ul className="mt-5 space-y-4">
        {parts.map((part) => (
          <li key={part.key}>
            <div className="flex justify-between text-sm">
              <span className="font-medium">{part.label}</span>
              <span className="tabular-nums text-stone-600">
                {part.points.toFixed(1)} of {part.maxPoints.toFixed(0)} pts
              </span>
            </div>
            <div
              role="meter"
              aria-label={part.label}
              aria-valuemin={0}
              aria-valuemax={part.maxPoints}
              aria-valuenow={Number(part.points.toFixed(1))}
              className="mt-1 h-2 overflow-hidden rounded-full bg-stone-100"
            >
              <div
                className="h-full rounded-full bg-stone-800"
                style={{ width: `${(part.points / part.maxPoints) * 100}%` }}
              />
            </div>
            <p className="mt-1 text-xs text-stone-500">{part.detail}</p>
          </li>
        ))}
      </ul>

      {spikeDiscounted && (
        <p className="mt-4 rounded-md bg-amber-50 p-3 text-xs text-amber-900">
          Growth points are halved because the rise has lasted one week or less, so a one-off spike does not outrank a
          sustained trend.
        </p>
      )}
    </section>
  )
}
