import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'

import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders } from '../test/render'
// Load the lazy page up front so the first test does not wait on the dynamic import.
import './ReportPage'

const token = { accessToken: 'jwt-123', tokenType: 'Bearer', expiresInSeconds: 28800 }

const regions = [
  { code: 'US', name: 'United States', preset: true, hasData: true },
  { code: 'GB', name: 'United Kingdom', preset: true, hasData: true },
]

const pending = {
  id: 5,
  status: 'PENDING',
  region: 'GB',
  content: null,
  citations: null,
  error: null,
  createdAt: '2026-12-01T00:00:00Z',
  completedAt: null,
}

const completed = {
  ...pending,
  status: 'COMPLETED',
  content: '# Trend report: GB\n\n- **quiet luxury** (AESTHETIC): score 65.5\n\nSource: Google Trends\n',
  citations: [{ index: 1, articleId: 3, title: 'The new minimalism', url: 'https://example.com/a' }],
  completedAt: '2026-12-01T00:00:05Z',
}

async function signIn() {
  await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'password123')
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('reports', () => {
  it('generates a report for the chosen region and polls until it is ready', async () => {
    const routes: Parameters<typeof mockFetch>[0] = {
      'POST /api/auth/login': { body: token },
      'GET /api/regions': { body: regions },
      'POST /api/reports': { status: 202, body: { id: 5, status: 'PENDING' } },
      'GET /api/reports/5': { body: pending },
    }
    const calls = mockFetch(routes)
    renderWithProviders(<AppRoutes />, { route: '/reports' })
    await signIn()

    await screen.findByRole('option', { name: 'United Kingdom' })
    await userEvent.selectOptions(screen.getByLabelText('Region'), 'GB')
    await userEvent.click(screen.getByRole('button', { name: 'Generate report' }))

    expect(await screen.findByText('Your report is queued…')).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST' && c.url === '/api/reports')?.body).toBe('{"region":"GB"}')

    routes['GET /api/reports/5'] = { body: completed }
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Trend report: GB' }, { timeout: 8000 }),
    ).toBeInTheDocument()
    expect(screen.getByText('quiet luxury').tagName).toBe('STRONG')
    expect(screen.getByRole('link', { name: 'The new minimalism' })).toHaveAttribute('href', 'https://example.com/a')
  }, 15_000) // waits for a real poll interval

  it('shows the reason when a report fails, and an error when it does not exist', async () => {
    mockFetch({
      'POST /api/auth/login': { body: token },
      'GET /api/reports/6': { body: { ...pending, id: 6, status: 'FAILED', error: 'Out of tokens' } },
      'GET /api/reports/999': { status: 404, body: { detail: 'Report 999 not found' } },
    })
    const { unmount } = renderWithProviders(<AppRoutes />, { route: '/reports/6' })
    await signIn()
    expect(await screen.findByRole('alert')).toHaveTextContent('Out of tokens')
    unmount()

    renderWithProviders(<AppRoutes />, { route: '/reports/999' })
    await signIn()
    expect(await screen.findByRole('alert')).toHaveTextContent('Report 999 not found')
  })

  it('keeps the form usable when starting a report fails', async () => {
    mockFetch({
      'POST /api/auth/login': { body: token },
      'GET /api/regions': { body: regions },
      'POST /api/reports': { status: 429, body: { detail: 'Too many reports' } },
    })
    renderWithProviders(<AppRoutes />, { route: '/reports' })
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Generate report' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Too many reports')
    expect(screen.getByRole('button', { name: 'Generate report' })).toBeEnabled()
  })
})
