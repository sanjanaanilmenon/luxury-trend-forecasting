import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { REGION_POLL_LIMIT_MS, REGION_POLL_MS, TRENDS_REFETCH_MS } from '../api/trends'
import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders, signIn, signInRoute } from '../test/render'
// Load the lazy chart up front so the tests do not wait on the dynamic import.
import '../components/TopScoresChart'

const regions = [
  { code: 'US', name: 'United States', preset: true, hasData: true },
  { code: 'FR', name: 'France', preset: true, hasData: true },
  { code: 'ES', name: 'Spain', preset: false, hasData: true },
]

const countries = [
  { code: 'FR', name: 'France' },
  { code: 'JP', name: 'Japan' },
  { code: 'BR', name: 'Brazil' },
  { code: 'ES', name: 'Spain' },
]

const items = [
  { id: 1, label: 'quiet luxury', category: 'AESTHETIC', score: 72.4, scoredAt: '2026-12-01T00:00:00Z' },
  { id: 2, label: 'ballet flats', category: 'PRODUCT', score: 51.2, scoredAt: '2026-12-01T00:00:00Z' },
  { id: 3, label: 'linen', category: 'MATERIAL', score: null, scoredAt: null },
]

function trends(rows: unknown[], regionStatus?: unknown) {
  return {
    region: 'US',
    dataLastUpdated: rows.length > 0 ? '2026-12-01T12:00:00Z' : null,
    source: 'Source: Google Trends',
    trends: { items: rows, page: 0, size: 20, totalElements: rows.length, totalPages: 1 },
    ...(regionStatus === undefined ? {} : { regionStatus }),
  }
}

const fetching = { state: 'FETCHING', message: null, termLimit: 20 }

function mockDashboard(body: unknown) {
  const routes: Parameters<typeof mockFetch>[0] = {
    ...signInRoute,
    'GET /api/regions': { body: regions },
    'GET /api/regions/countries': { body: countries },
    'GET /api/trends': { body },
  }
  const calls = mockFetch(routes)
  const count = (path: string) => calls.filter((c) => c.url.split('?')[0] === path).length
  return { routes, calls, count }
}

afterEach(() => {
  vi.useRealTimers()
})

describe('dashboard', () => {
  it('charts the scored trends beside the list, with source, date and a comparability note', async () => {
    mockDashboard(trends(items))
    renderWithProviders(<AppRoutes />)
    await signIn()

    const chart = await screen.findByRole('figure', { name: /highest trend scores/ })
    expect(within(chart).getByText('Quiet Luxury')).toBeInTheDocument()
    expect(within(chart).getByText('Ballet Flats')).toBeInTheDocument()
    expect(within(chart).queryByText('Linen')).not.toBeInTheDocument()
    expect(within(screen.getByRole('table')).getByRole('link', { name: 'linen' })).toBeInTheDocument()
    expect(screen.getByText(/Source: Google Trends · Data last updated .*2026/)).toBeInTheDocument()
    expect(screen.getByText(/not comparable across regions/)).toBeInTheDocument()
  })

  it('offers preset regions first, then every other country once', async () => {
    const { calls } = mockDashboard(trends(items))
    renderWithProviders(<AppRoutes />)
    await signIn()

    await screen.findByRole('option', { name: 'Japan' })
    const groups = within(screen.getByLabelText('Region')).getAllByRole('group')
    const names = groups.map((g) => within(g).getAllByRole('option').map((o) => o.textContent))
    expect(names).toEqual([
      ['United States', 'France'],
      ['Brazil', 'Japan', 'Spain'],
    ])

    await userEvent.selectOptions(screen.getByLabelText('Region'), 'JP')
    await waitFor(() => expect(calls.some((c) => c.url.includes('region=JP'))).toBe(true))
  })

  it('still works when the backend has no country list or region status', async () => {
    const { routes } = mockDashboard(trends([]))
    routes['GET /api/regions/countries'] = { status: 404, body: { title: 'Not Found' } }
    renderWithProviders(<AppRoutes />, { route: '/?region=de' })
    await signIn()

    expect(await screen.findByText(/No trends for this region yet/)).toBeInTheDocument()
    expect(screen.getByLabelText('Region')).toHaveValue('DE')
    expect(await screen.findByRole('option', { name: 'France' })).toBeInTheDocument()
  })

  it('polls while a region is being fetched, then shows it with its term limit', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const { routes, count } = mockDashboard(trends([], fetching))
    renderWithProviders(<AppRoutes />, { route: '/?region=JP' })
    await signIn()

    expect(await screen.findByText('Fetching this region…')).toBeInTheDocument()
    expect(screen.queryByText(/No trends for this region yet/)).not.toBeInTheDocument()
    const before = count('/api/trends')
    await act(() => vi.advanceTimersByTimeAsync(REGION_POLL_MS))
    expect(count('/api/trends')).toBeGreaterThan(before)

    const regionLoads = count('/api/regions')
    routes['GET /api/trends'] = { body: trends(items, { state: 'READY', message: null, termLimit: 15 }) }
    await act(() => vi.advanceTimersByTimeAsync(REGION_POLL_MS))
    expect(await screen.findByText('Showing top 15 terms for this region')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'quiet luxury' })).toBeInTheDocument()
    expect(screen.queryByText('Fetching this region…')).not.toBeInTheDocument()
    expect(count('/api/regions')).toBe(regionLoads + 1) // the new region is now listed as having data

    // Ready: back to the slow refresh.
    const ready = count('/api/trends')
    await act(() => vi.advanceTimersByTimeAsync(REGION_POLL_MS * 5))
    expect(count('/api/trends')).toBe(ready)
    await act(() => vi.advanceTimersByTimeAsync(TRENDS_REFETCH_MS))
    expect(count('/api/trends')).toBe(ready + 1)
  })

  it('stops polling after the limit and lets the user check again', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const { count } = mockDashboard(trends([], fetching))
    renderWithProviders(<AppRoutes />, { route: '/?region=JP' })
    await signIn()
    await screen.findByText('Fetching this region…')

    await act(() => vi.advanceTimersByTimeAsync(REGION_POLL_LIMIT_MS))
    expect(await screen.findByText('Still fetching this region')).toBeInTheDocument()
    const stopped = count('/api/trends')
    await act(() => vi.advanceTimersByTimeAsync(REGION_POLL_MS * 5))
    expect(count('/api/trends')).toBe(stopped)

    vi.useRealTimers()
    await userEvent.click(screen.getByRole('button', { name: 'Check again' }))
    expect(await screen.findByText('Fetching this region…')).toBeInTheDocument()
    await waitFor(() => expect(count('/api/trends')).toBe(stopped + 1))
  })

  it('says when a region is incomplete and still shows its trends', async () => {
    mockDashboard(trends(items, { state: 'READY', message: 'Some terms could not be updated.', termLimit: null }))
    renderWithProviders(<AppRoutes />)
    await signIn()

    expect(await screen.findByText('Some terms could not be updated.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'quiet luxury' })).toBeInTheDocument()
  })

  it('shows why a region is unavailable', async () => {
    mockDashboard(trends([], { state: 'UNAVAILABLE', message: 'Monthly search quota reached.', termLimit: null }))
    renderWithProviders(<AppRoutes />, { route: '/?region=JP' })
    await signIn()

    expect(await screen.findByText('Monthly search quota reached.')).toBeInTheDocument()
    expect(screen.queryByText(/No trends for this region yet/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Showing top/)).not.toBeInTheDocument()
  })
})
