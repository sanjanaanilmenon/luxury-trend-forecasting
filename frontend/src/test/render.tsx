import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'

import { AuthProvider } from '../auth/AuthContext'

/** Renders with the same providers as the app, starting at the given URL. */
export function renderWithProviders(ui: ReactNode, { route = '/' }: { route?: string } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  )
}

/** Signs in through the login form; needs a "POST /api/auth/login" mock such as signInRoute. */
export async function signIn() {
  await userEvent.type(screen.getByLabelText('Email'), 'me@example.com')
  await userEvent.type(screen.getByLabelText('Password'), 'password123')
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

export const signInRoute = {
  'POST /api/auth/login': { body: { accessToken: 'jwt-123', tokenType: 'Bearer', expiresInSeconds: 28800 } },
}

export interface MockRoute {
  status?: number
  body?: unknown
  /** Sent as is instead of body, for responses that are not JSON. */
  raw?: string
  headers?: Record<string, string>
}

/**
 * Stubs fetch with responses keyed by "METHOD path" (query string ignored). Returns the recorded calls. Changing
 * the routes object later changes the responses that follow.
 */
export function mockFetch(routes: Record<string, MockRoute>) {
  const calls: { method: string; url: string; headers: Headers; body: unknown }[] = []
  globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    calls.push({ method, url, headers: new Headers(init?.headers), body: init?.body })
    const route = routes[`${method} ${url.split('?')[0]}`]
    if (!route) return new Response(JSON.stringify({ title: `No mock for ${method} ${url}` }), { status: 500 })
    const status = route.status ?? 200
    return new Response(status === 204 ? null : (route.raw ?? JSON.stringify(route.body ?? {})), {
      status,
      headers: { 'Content-Type': 'application/json', ...route.headers },
    })
  }) as typeof fetch
  return calls
}
