import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'

import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders } from '../test/render'
// Load the lazy page (and Recharts) up front so the first test does not wait on the dynamic import.
import './TrendDetailPage'

const token = { accessToken: 'jwt-123', tokenType: 'Bearer', expiresInSeconds: 28800 }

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

async function signIn() {
  await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'password123')
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('trend detail page', () => {
  it('opens from the dashboard and explains the score', async () => {
    const calls = mockFetch({
      'POST /api/auth/login': { body: token },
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
      'POST /api/auth/login': { body: token },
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
})
