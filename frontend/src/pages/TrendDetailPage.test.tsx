import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'

import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders, signIn, signInRoute } from '../test/render'
// Load the lazy page (and Recharts) up front so the first test does not wait on the dynamic import.
import './TrendDetailPage'

const trendsResponse = {
  region: 'GB',
  dataLastUpdated: '2026-12-01T00:00:00Z',
  source: 'Source: Google Trends',
  trends: {
    items: [{ id: 7, label: 'quiet luxury', category: 'AESTHETIC', score: 65.5, scoredAt: '2026-12-01T00:00:00Z' }],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
  },
}

const detail = {
  id: 7,
  label: 'quiet luxury',
  category: 'AESTHETIC',
  status: 'ACTIVE',
  firstSeenAt: '2026-01-01T00:00:00Z',
  region: 'GB',
  latestScore: {
    score: 65.5,
    scoredAt: '2026-12-01T00:00:00Z',
    components: {
      level: 60,
      baseline: 33.3,
      growth: 0.8,
      durationWeeks: 6,
      levelPart: 0.6,
      growthPart: 0.8,
      durationPart: 0.5,
    },
  },
  articles: [],
}

const history = {
  trendId: 7,
  region: 'GB',
  interest: [
    { weekStart: '2026-11-02', interest: 40 },
    { weekStart: '2026-11-09', interest: 55 },
    { weekStart: '2026-11-16', interest: 62 },
  ],
  scores: [],
}

describe('trend detail page', () => {
  it('opens from the dashboard and explains the score', async () => {
    const calls = mockFetch({
      ...signInRoute,
      'GET /api/trends': { body: trendsResponse },
      'GET /api/regions': { body: [{ code: 'GB', name: 'United Kingdom', preset: true, hasData: true }] },
      'GET /api/trends/7': { body: detail },
      'GET /api/trends/7/history': { body: history },
    })
    renderWithProviders(<AppRoutes />, { route: '/?region=GB' })
    await signIn()

    await userEvent.click(await screen.findByRole('link', { name: 'quiet luxury' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'quiet luxury' })).toBeInTheDocument()
    expect(screen.getByText('Aesthetic · GB')).toBeInTheDocument()
    expect(screen.getByTestId('score-total')).toHaveTextContent('65.5')
    expect(screen.getByRole('meter', { name: 'Growth' })).toHaveAttribute('aria-valuenow', '32')
    expect(screen.getByText(/\+80% compared with the 12 weeks before/)).toBeInTheDocument()
    expect(screen.getByText(/No linked articles yet/)).toBeInTheDocument()
    expect(screen.queryByText(/Growth points are halved/)).not.toBeInTheDocument()

    // The region carries through from the dashboard to both detail requests.
    expect(calls.find((c) => c.url.startsWith('/api/trends/7?'))?.url).toContain('region=GB')
    expect(calls.find((c) => c.url.startsWith('/api/trends/7/history'))?.url).toContain('region=GB')
    expect(screen.getByRole('link', { name: /Back to top trends/ })).toHaveAttribute('href', '/?region=GB')
  })

  it('handles an unscored term and a missing trend', async () => {
    mockFetch({
      ...signInRoute,
      'GET /api/trends/8': { body: { ...detail, id: 8, label: 'linen', latestScore: null } },
      'GET /api/trends/8/history': { body: { ...history, interest: [] } },
      'GET /api/trends/999': { status: 404, body: { detail: 'Trend 999 not found' } },
      'GET /api/trends/999/history': { status: 404, body: { detail: 'Trend 999 not found' } },
    })
    const { unmount } = renderWithProviders(<AppRoutes />, { route: '/trends/8?region=GB' })
    await signIn()

    expect(await screen.findByText(/Not scored in this region yet/)).toBeInTheDocument()
    expect(await screen.findByText('No search interest data for this region yet.')).toBeInTheDocument()
    unmount()

    renderWithProviders(<AppRoutes />, { route: '/trends/999' })
    await signIn()
    expect(await screen.findByRole('alert')).toHaveTextContent('Trend 999 not found')
  })

  async function openWithScores(scores: { scoredAt: string; score: number }[]) {
    mockFetch({
      ...signInRoute,
      'GET /api/trends/7': { body: detail },
      'GET /api/trends/7/history': { body: { ...history, scores } },
    })
    renderWithProviders(<AppRoutes />, { route: '/trends/7?region=GB' })
    await signIn()
    return screen.findByRole('region', { name: 'Score history' })
  }

  it('charts the score history and lists it as a table', async () => {
    const section = await openWithScores([
      { scoredAt: '2026-11-16T12:00:00Z', score: 48.25 },
      { scoredAt: '2026-11-23T12:00:00Z', score: 57 },
      { scoredAt: '2026-11-30T12:00:00Z', score: 65.5 },
    ])

    const chart = within(section).getByRole('figure', { name: 'Trend score history chart' })
    expect(chart.querySelectorAll('.recharts-line-dot')).toHaveLength(3)
    const cells = within(section).getAllByRole('cell', { hidden: true })
    expect(cells.map((c) => c.textContent)).toEqual(['48.3', '57.0', '65.5'])
    expect(within(section).getAllByRole('rowheader', { hidden: true })).toHaveLength(3)
  })

  it.each([
    ['no scores', [], /No scores in the last 12 months/],
    ['one score', [{ scoredAt: '2026-11-30T12:00:00Z', score: 65.5 }], /Scored once so far: 65\.5 on .*2026/],
  ])('explains a history with %s instead of charting it', async (_name, scores, message) => {
    const section = await openWithScores(scores)
    expect(within(section).getByText(message)).toBeInTheDocument()
    expect(within(section).queryByRole('figure')).not.toBeInTheDocument()
    expect(screen.getByRole('figure', { name: 'Weekly search interest chart' })).toBeInTheDocument()
  })
})
