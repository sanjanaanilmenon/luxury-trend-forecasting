import type { ActivityPoint, CompetitorActivity } from '../api/types'

/** One day in the comparison; a brand is missing from points when nothing was collected for it that day. */
export interface MentionRow {
  date: string
  points: Record<number, ActivityPoint>
}

export interface Spike extends ActivityPoint {
  brandId: number
  brandName: string
}

const DAY_MS = 24 * 60 * 60 * 1000

/** Lines the brands up by day, first to last, including days without data so that gaps show at their true width. */
export function mentionRows(brands: CompetitorActivity[]): MentionRow[] {
  const byDate = new Map<string, MentionRow['points']>()
  for (const brand of brands) {
    for (const point of brand.activity) {
      const points = byDate.get(point.date) ?? {}
      points[brand.id] = point
      byDate.set(point.date, points)
    }
  }
  const dates = [...byDate.keys()].sort()
  if (dates.length === 0) return []

  const rows: MentionRow[] = []
  const last = Date.parse(dates[dates.length - 1])
  for (let time = Date.parse(dates[0]); time <= last; time += DAY_MS) {
    const date = new Date(time).toISOString().slice(0, 10)
    rows.push({ date, points: byDate.get(date) ?? {} })
  }
  return rows
}

/** Every spike across the brands, newest first. */
export function listSpikes(brands: CompetitorActivity[]): Spike[] {
  return brands
    .flatMap((b) => b.activity.filter((p) => p.spike).map((p) => ({ ...p, brandId: b.id, brandName: b.brandName })))
    .sort((a, b) => b.date.localeCompare(a.date) || a.brandName.localeCompare(b.brandName))
}

/** Splits a comma-separated list of aliases, dropping blanks and repeats. */
export function parseAliases(text: string): string[] {
  const seen = new Map<string, string>()
  for (const alias of text.split(',').map((a) => a.trim())) {
    if (alias && !seen.has(alias.toLowerCase())) seen.set(alias.toLowerCase(), alias)
  }
  return [...seen.values()]
}
