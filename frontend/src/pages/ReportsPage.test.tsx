import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders, signIn, signInRoute } from '../test/render'
// Load the lazy page up front so the first test does not wait on the dynamic import.
import './ReportPage'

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

describe('reports', () => {
  it('generates a report for the chosen region and polls until it is ready', async () => {
    const routes: Parameters<typeof mockFetch>[0] = {
      ...signInRoute,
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
      ...signInRoute,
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
      ...signInRoute,
      'GET /api/regions': { body: regions },
      'POST /api/reports': { status: 429, body: { detail: 'Too many reports' } },
    })
    renderWithProviders(<AppRoutes />, { route: '/reports' })
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Generate report' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Too many reports')
    expect(screen.getByRole('button', { name: 'Generate report' })).toBeEnabled()
  })

  it('says when to try again after a rate limit', async () => {
    const routes: Parameters<typeof mockFetch>[0] = {
      ...signInRoute,
      'GET /api/regions': { body: regions },
      'POST /api/reports': { status: 429, body: { detail: 'Report limit reached' }, headers: { 'Retry-After': '290' } },
    }
    mockFetch(routes)
    renderWithProviders(<AppRoutes />, { route: '/reports' })
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Generate report' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Report limit reached. You can try again in 5 minutes.',
    )

    // CORS hides the header unless the backend exposes it.
    routes['POST /api/reports'] = { status: 429, body: { detail: 'Report limit reached' } }
    await userEvent.click(screen.getByRole('button', { name: 'Generate report' }))
    expect(
      await screen.findByText('Report limit reached. Please wait a while before trying again.'),
    ).toBeInTheDocument()
  })

  it('only offers regions with data to report on', async () => {
    const calls = mockFetch({ ...signInRoute, 'GET /api/regions': { body: regions } })
    renderWithProviders(<AppRoutes />, { route: '/reports' })
    await signIn()

    await screen.findByRole('option', { name: 'United Kingdom' })
    expect(screen.getAllByRole('option')).toHaveLength(2)
    expect(calls.some((c) => c.url === '/api/regions/countries')).toBe(false)
  })
})

describe('report export', () => {
  it('downloads the PDF with the token attached and releases the object URL', async () => {
    const calls = mockFetch({
      ...signInRoute,
      'GET /api/reports/5': { body: completed },
      'GET /api/reports/5/export': { raw: '%PDF-1.4', headers: { 'Content-Type': 'application/pdf' } },
    })
    const createObjectURL = vi.fn<(blob: Blob) => string>(() => 'blob:report')
    const revokeObjectURL = vi.fn()
    // jsdom has neither object URLs nor downloads.
    Object.assign(URL, { createObjectURL, revokeObjectURL })
    let downloaded: { href: string; name: string } | undefined
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      downloaded = { href: this.href, name: this.download }
    })
    renderWithProviders(<AppRoutes />, { route: '/reports/5' })
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Download PDF' }))

    await waitFor(() => expect(downloaded).toEqual({ href: 'blob:report', name: 'trend-report-GB-5.pdf' }))
    expect(await createObjectURL.mock.calls[0][0].text()).toBe('%PDF-1.4')
    expect(calls.find((c) => c.url === '/api/reports/5/export')?.headers.get('Authorization')).toBe('Bearer jwt-123')
    await waitFor(() => expect(revokeObjectURL).toHaveBeenCalledWith('blob:report'), { timeout: 3000 })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each([
    [{ status: 409, body: { detail: 'Report 5 is not completed' } }, 'Report 5 is not completed'],
    [{ status: 429, headers: { 'Retry-After': '30' } }, 'Too many requests. You can try again in 30 seconds.'],
    [{ status: 500, body: { title: 'Internal Server Error' } }, 'Internal Server Error'],
    [{ status: 503, raw: '<html>Service Unavailable</html>' }, 'The server is not responding.'],
  ])('shows why an export failed: %o', async (response, message) => {
    mockFetch({
      ...signInRoute,
      'GET /api/reports/5': { body: completed },
      'GET /api/reports/5/export': response,
    })
    renderWithProviders(<AppRoutes />, { route: '/reports/5' })
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Download PDF' }))
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('The PDF could not be downloaded.')
    expect(alert).toHaveTextContent(message)
    expect(screen.getByRole('button', { name: 'Download PDF' })).toBeEnabled()
  })

  it('offers no export until the report is complete', async () => {
    mockFetch({ ...signInRoute, 'GET /api/reports/5': { body: pending } })
    renderWithProviders(<AppRoutes />, { route: '/reports/5' })
    await signIn()

    await screen.findByText('Your report is queued…')
    expect(screen.queryByRole('button', { name: 'Download PDF' })).not.toBeInTheDocument()
  })
})
