// Turns a stored score's components into the "why this score" breakdown.
// Weights and windows mirror backend/.../scoring/TrendScorer.java; keep them in step if the scorer is tuned.

export const SCORE_WEIGHTS = { level: 0.35, growth: 0.4, duration: 0.25 } as const
export const RECENT_WEEKS = 4
export const BASELINE_WEEKS = 12
export const MAX_DURATION_WEEKS = 12

export interface ScorePart {
  key: 'level' | 'growth' | 'duration'
  label: string
  /** Points this part contributed to the 0-100 score. */
  points: number
  /** Most points this part can contribute. */
  maxPoints: number
  /** Plain-language reading of the raw value behind the part. */
  detail: string
}

export interface ScoreExplanation {
  parts: ScorePart[]
  /** True when growth credit was halved because the rise has lasted one week or less. */
  spikeDiscounted: boolean
}

export function explainScore(components: Record<string, number>): ScoreExplanation {
  const level = components.level ?? 0
  const growth = components.growth ?? 0
  const weeks = components.durationWeeks ?? 0

  const parts: ScorePart[] = [
    {
      key: 'level',
      label: 'Search level',
      points: 100 * SCORE_WEIGHTS.level * (components.levelPart ?? 0),
      maxPoints: 100 * SCORE_WEIGHTS.level,
      detail: `Average interest of ${level.toFixed(0)} over the last ${RECENT_WEEKS} weeks (100 = the anchor term's average week)`,
    },
    {
      key: 'growth',
      label: 'Growth',
      points: 100 * SCORE_WEIGHTS.growth * (components.growthPart ?? 0),
      maxPoints: 100 * SCORE_WEIGHTS.growth,
      detail: `${formatPercent(growth)} compared with the ${BASELINE_WEEKS} weeks before`,
    },
    {
      key: 'duration',
      label: 'Duration',
      points: 100 * SCORE_WEIGHTS.duration * (components.durationPart ?? 0),
      maxPoints: 100 * SCORE_WEIGHTS.duration,
      detail:
        weeks === 0
          ? 'Not currently above its baseline'
          : `Above its baseline for ${weeks} week${weeks === 1 ? '' : 's'} in a row` +
            (weeks >= MAX_DURATION_WEEKS ? ' (maximum credit)' : ''),
    },
  ]

  return { parts, spikeDiscounted: growth > 0 && weeks <= 1 }
}

function formatPercent(fraction: number): string {
  const pct = Math.round(fraction * 100)
  return `${pct > 0 ? '+' : ''}${pct}%`
}
