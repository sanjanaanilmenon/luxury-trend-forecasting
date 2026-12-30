import { describe, expect, it } from 'vitest'

import type { ActivityPoint } from '../api/types'
import { listSpikes, mentionRows, parseAliases } from './mentions'

const point = (date: string, mentionCount: number, spike = false): ActivityPoint => ({
  date,
  mentionCount,
  zScore: spike ? 2.5 : 0,
  spike,
})

const gucci = { id: 1, brandName: 'Gucci', activity: [point('2026-02-27', 4), point('2026-03-02', 30, true)] }
const prada = { id: 2, brandName: 'Prada', activity: [point('2026-02-28', 0), point('2026-03-03', 21, true)] }

describe('mentionRows', () => {
  it('covers every day and tells a day without data from a day without mentions', () => {
    const rows = mentionRows([gucci, prada])
    expect(rows.map((r) => r.date)).toEqual(['2026-02-27', '2026-02-28', '2026-03-01', '2026-03-02', '2026-03-03'])
    expect(rows[1].points[1]).toBeUndefined()
    expect(rows[1].points[2].mentionCount).toBe(0)
    expect(rows[2].points).toEqual({})
  })

  it('is empty when nothing has been collected', () => {
    expect(mentionRows([{ ...gucci, activity: [] }])).toEqual([])
  })
})

describe('listSpikes', () => {
  it('lists spikes across brands, newest first', () => {
    expect(listSpikes([gucci, prada]).map((s) => `${s.brandName} ${s.date}`)).toEqual([
      'Prada 2026-03-03',
      'Gucci 2026-03-02',
    ])
  })
})

describe('parseAliases', () => {
  it('trims, and drops blanks and repeats', () => {
    expect(parseAliases(' LV, Vuitton,, lv ,')).toEqual(['LV', 'Vuitton'])
    expect(parseAliases('')).toEqual([])
  })
})
