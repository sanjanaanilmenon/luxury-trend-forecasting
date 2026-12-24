import { describe, expect, it } from 'vitest'

import { explainScore } from './score'

describe('explainScore', () => {
  it('turns components into points that add up to the score', () => {
    // A sustained riser: level 60, +80% growth, 6 weeks above baseline.
    const components = {
      level: 60,
      baseline: 33.3,
      growth: 0.8,
      durationWeeks: 6,
      levelPart: 0.6,
      growthPart: 0.8,
      durationPart: 0.5,
    }
    const { parts, spikeDiscounted } = explainScore(components)

    expect(parts.map((p) => p.maxPoints)).toEqual([35, 40, 25])
    expect(parts.map((p) => Number(p.points.toFixed(1)))).toEqual([21, 32, 12.5])
    expect(parts.reduce((sum, p) => sum + p.points, 0)).toBeCloseTo(65.5)
    expect(parts[1].detail).toContain('+80%')
    expect(parts[2].detail).toContain('6 weeks in a row')
    expect(spikeDiscounted).toBe(false)
  })

  it('flags a one-week rise as spike-discounted', () => {
    const { parts, spikeDiscounted } = explainScore({ growth: 2.5, durationWeeks: 1, growthPart: 0.5 })
    expect(spikeDiscounted).toBe(true)
    expect(parts[2].detail).toContain('1 week in a row')
  })

  it('describes a declining term without a spike warning', () => {
    const { parts, spikeDiscounted } = explainScore({ level: 20, growth: -0.3, durationWeeks: 0 })
    expect(parts[1].detail).toContain('-30%')
    expect(parts[2].detail).toBe('Not currently above its baseline')
    expect(spikeDiscounted).toBe(false)
  })
})
