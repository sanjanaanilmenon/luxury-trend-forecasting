import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { describe, expect, it } from 'vitest'

import { RequireAuth } from './auth/RequireAuth'
import { Layout } from './components/Layout'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { mockFetch, renderWithProviders } from './test/render'

const trendsResponse = {
  region: 'US',
  dataLastUpdated: '2026-12-01T00:00:00Z',
  source: 'Source: Google Trends',
  trends: {
    items: [
      { id: 1, label: 'quiet luxury', category: 'AESTHETIC', score: 72.4, scoredAt: '2026-12-01T00:00:00Z' },
      { id: 2, label: 'linen', category: 'MATERIAL', score: null, scoredAt: null },
    ],
    page: 0,
    size: 20,
    totalElements: 2,
    totalPages: 1,
  },
}

function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
        </Route>
      </Route>
    </Routes>
  )
}

describe('auth flow', () => {
  it('redirects to login, signs in, then shows the dashboard with the token attached', async () => {
    const calls = mockFetch({
      'POST /api/auth/login': { body: { accessToken: 'jwt-123', tokenType: 'Bearer', expiresInSeconds: 28800 } },
      'GET /api/trends': { body: trendsResponse },
      'GET /api/regions': { body: [{ code: 'US', name: 'United States', preset: true, hasData: true }] },
    })
    renderWithProviders(<AppRoutes />)

    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'password123')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('quiet luxury')).toBeInTheDocument()
    expect(screen.getByText('72.4')).toBeInTheDocument()
    expect(screen.getByText('–')).toBeInTheDocument() // unscored term
    const trendsCall = calls.find((c) => c.url.startsWith('/api/trends'))
    expect(trendsCall?.headers.get('Authorization')).toBe('Bearer jwt-123')
    expect(trendsCall?.url).toContain('region=US')
  })

  it('shows the server error message when login fails', async () => {
    mockFetch({ 'POST /api/auth/login': { status: 401, body: { detail: 'Invalid email or password' } } })
    renderWithProviders(<AppRoutes />, { route: '/login' })

    await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'wrong-pass')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password')
  })

  it('signs the user out when the API rejects the token', async () => {
    mockFetch({
      'POST /api/auth/login': { body: { accessToken: 'expired', tokenType: 'Bearer', expiresInSeconds: 1 } },
      'GET /api/trends': { status: 401, body: { title: 'Unauthorized' } },
      'GET /api/regions': { status: 401, body: { title: 'Unauthorized' } },
    })
    renderWithProviders(<AppRoutes />)

    await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
    await userEvent.type(screen.getByLabelText('Password'), 'password123')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument())
  })
})
