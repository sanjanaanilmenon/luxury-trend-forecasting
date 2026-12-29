import { useQuery } from '@tanstack/react-query'
import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { api } from '../api/client'
import { mockFetch, renderWithProviders } from '../test/render'
import { SLOW_AFTER_MS } from './Loading'
import { QueryState } from './QueryState'

function Page() {
  const query = useQuery({ queryKey: ['thing'], queryFn: () => api<{ name: string }>('/api/thing') })
  return (
    <>
      <button onClick={() => void query.refetch()}>Refresh</button>
      <QueryState query={query}>{(data) => <p>{data.name}</p>}</QueryState>
    </>
  )
}

afterEach(() => {
  vi.useRealTimers()
})

describe('QueryState', () => {
  it('explains the wait only once loading is slow', () => {
    vi.useFakeTimers()
    globalThis.fetch = () => new Promise(() => {})
    renderWithProviders(<Page />)

    expect(screen.getByText('Loading…')).toBeInTheDocument()
    expect(screen.queryByText(/can take a minute or two to wake up/)).not.toBeInTheDocument()
    act(() => vi.advanceTimersByTime(SLOW_AFTER_MS))
    expect(screen.getByText(/can take a minute or two to wake up/)).toBeInTheDocument()
  })

  it('explains a network failure and recovers on retry', async () => {
    globalThis.fetch = () => Promise.reject(new TypeError('Failed to fetch'))
    renderWithProviders(<Page />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not reach the server.')

    mockFetch({ 'GET /api/thing': { body: { name: 'silk' } } })
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('silk')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('keeps showing data when a refresh fails', async () => {
    const routes: Parameters<typeof mockFetch>[0] = { 'GET /api/thing': { body: { name: 'silk' } } }
    mockFetch(routes)
    renderWithProviders(<Page />)
    await screen.findByText('silk')

    routes['GET /api/thing'] = { status: 502, raw: 'Bad Gateway' }
    await userEvent.click(screen.getByRole('button', { name: 'Refresh' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not refresh')
    expect(screen.getByText('silk')).toBeInTheDocument()
  })
})
