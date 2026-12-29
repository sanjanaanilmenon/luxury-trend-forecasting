import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'

import { AppRoutes } from '../routes'
import { mockFetch, renderWithProviders, signIn, signInRoute } from '../test/render'
// Load the lazy page (and Recharts) up front so the first test does not wait on the dynamic import.
import './CompetitorsPage'

const brands = ['Chanel', 'Dior', 'Gucci', 'Hermes', 'Loewe', 'Prada'].map((brandName, i) => ({
  id: i + 1,
  brandName,
  aliases: brandName === 'Dior' ? ['Christian Dior', 'CD'] : [],
}))

function page(items: unknown[]) {
  return { items, page: 0, size: 100, totalElements: items.length, totalPages: 1 }
}

const chanel = {
  id: 1,
  brandName: 'Chanel',
  activity: [
    { date: '2026-11-01', mentionCount: 10, zScore: null, spike: false },
    { date: '2026-11-02', mentionCount: 42, zScore: 3.14, spike: true },
    { date: '2026-11-03', mentionCount: 11, zScore: 0.1, spike: false },
  ],
}

const dior = { id: 2, brandName: 'Dior', activity: [{ date: '2026-11-02', mentionCount: 7, zScore: 0, spike: false }] }

async function open(routes: Parameters<typeof mockFetch>[0]) {
  Object.assign(routes, signInRoute)
  const calls = mockFetch(routes)
  renderWithProviders(<AppRoutes />, { route: '/competitors' })
  await signIn()
  return calls
}

describe('competitors page', () => {
  it('is reachable from the navigation and explains an empty list', async () => {
    mockFetch({ ...signInRoute, 'GET /api/competitors': { body: page([]) } })
    renderWithProviders(<AppRoutes />)
    await signIn()

    await userEvent.click(await screen.findByRole('link', { name: 'Competitors' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Competitors' })).toBeInTheDocument()
    expect(await screen.findByText(/You are not tracking any brands yet/)).toBeInTheDocument()
  })

  it('shows an error when the list cannot be loaded', async () => {
    await open({ 'GET /api/competitors': { status: 500, body: { detail: 'Database down' } } })
    expect(await screen.findByRole('alert')).toHaveTextContent('Database down')
  })

  it('adds a brand with aliases', async () => {
    const routes: Parameters<typeof mockFetch>[0] = {
      'GET /api/competitors': { body: page([]) },
      'POST /api/competitors': { status: 201, body: { id: 9, brandName: 'Louis Vuitton', aliases: ['LV', 'Vuitton'] } },
    }
    const calls = await open(routes)
    await userEvent.type(await screen.findByLabelText('Brand name'), ' Louis Vuitton ')
    await userEvent.type(screen.getByLabelText(/Other names/), 'LV, Vuitton, ')
    routes['GET /api/competitors'] = {
      body: page([{ id: 9, brandName: 'Louis Vuitton', aliases: ['LV', 'Vuitton'] }]),
    }
    await userEvent.click(screen.getByRole('button', { name: 'Add brand' }))

    expect(await screen.findByText(/Added Louis Vuitton/)).toBeInTheDocument()
    expect(calls.find((c) => c.method === 'POST' && c.url === '/api/competitors')?.body).toBe(
      '{"brandName":"Louis Vuitton","aliases":["LV","Vuitton"]}',
    )
    expect(screen.getByRole('checkbox', { name: 'Compare Louis Vuitton' })).toBeInTheDocument()
    expect(screen.getByText('Also known as LV, Vuitton')).toBeInTheDocument()
    expect(screen.getByLabelText('Brand name')).toHaveValue('')
  })

  it('reports a duplicate and keeps what was typed', async () => {
    await open({
      'GET /api/competitors': { body: page(brands) },
      'POST /api/competitors': { status: 409, body: { detail: 'Already tracking Gucci' } },
    })
    const input = await screen.findByLabelText('Brand name')
    await userEvent.type(input, 'Gucci{Enter}')

    expect(await screen.findByRole('alert')).toHaveTextContent('Already tracking Gucci')
    expect(input).toHaveValue('Gucci')
    expect(input).toHaveFocus()
  })

  it('rejects a blank name and too many aliases without calling the API', async () => {
    const calls = await open({ 'GET /api/competitors': { body: page([]) } })
    const input = await screen.findByLabelText('Brand name')
    await userEvent.type(input, '  {Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('Enter a brand name.')

    await userEvent.type(input, 'Gucci')
    await userEvent.type(screen.getByLabelText(/Other names/), 'a,b,c,d,e,f,g,h,i,j,k{Enter}')
    expect(screen.getByRole('alert')).toHaveTextContent('Enter at most 10 other names.')
    expect(calls.some((c) => c.method === 'POST' && c.url === '/api/competitors')).toBe(false)
  })

  it('removes a brand only after confirmation', async () => {
    const routes: Parameters<typeof mockFetch>[0] = {
      'GET /api/competitors': { body: page(brands) },
      'DELETE /api/competitors/3': { status: 204 },
    }
    const calls = await open(routes)
    const deletes = () => calls.filter((c) => c.method === 'DELETE').length

    await userEvent.click(await screen.findByRole('button', { name: 'Remove Gucci' }))
    const confirm = screen.getByRole('group', { name: 'Confirm removing Gucci' })
    expect(within(confirm).getByRole('button', { name: 'Keep it' })).toHaveFocus()
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('group', { name: 'Confirm removing Gucci' })).not.toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Remove Gucci' })).toHaveFocus())
    expect(deletes()).toBe(0)

    await userEvent.click(screen.getByRole('button', { name: 'Remove Gucci' }))
    routes['GET /api/competitors'] = { body: page(brands.filter((b) => b.id !== 3)) }
    await userEvent.click(screen.getByRole('button', { name: 'Yes, remove' }))
    await waitFor(() => expect(screen.queryByText('Gucci')).not.toBeInTheDocument())
    expect(deletes()).toBe(1)
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Tracked brands' })).toHaveFocus())
  })

  it('compares brands, marking spikes in the chart, as text and in the table', async () => {
    const calls = await open({
      'GET /api/competitors': { body: page(brands) },
      'GET /api/competitors/compare': { body: [dior, chanel] },
    })
    expect(await screen.findByText(/Select a brand to see its mentions/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Compare Chanel' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Compare Dior' }))

    const chart = await screen.findByRole('figure', { name: 'Daily mentions of Chanel, Dior' })
    expect(within(chart).getAllByTestId('spike-marker')).toHaveLength(1)
    const spikes = screen.getByRole('region', { name: 'Unusual spikes' })
    expect(within(spikes).getByRole('listitem')).toHaveTextContent(
      /Chanel, .*2026: 42 mentions \(3\.1 standard deviations above average\)/,
    )
    expect(screen.getByRole('cell', { name: '42 (spike)', hidden: true })).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Period'), 'Last 30 days')
    await waitFor(() => {
      const last = new URL(calls.at(-1)!.url, 'http://localhost')
      expect(last.searchParams.get('ids')).toBe('1,2')
      expect(last.searchParams.get('days')).toBe('30')
    })
  })

  it('allows at most five brands at a time', async () => {
    await open({
      'GET /api/competitors': { body: page(brands) },
      'GET /api/competitors/compare': { body: brands.map((b) => ({ ...b, activity: [] })) },
    })
    for (const name of ['Chanel', 'Dior', 'Gucci', 'Hermes', 'Loewe']) {
      await userEvent.click(await screen.findByRole('checkbox', { name: `Compare ${name}` }))
    }
    expect(screen.getByRole('checkbox', { name: 'Compare Prada' })).toBeDisabled()
    expect(screen.getByText(/5 selected/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('checkbox', { name: 'Compare Dior' }))
    expect(screen.getByRole('checkbox', { name: 'Compare Prada' })).toBeEnabled()
  })

  it('says so when a brand has no collected data yet', async () => {
    await open({
      'GET /api/competitors': { body: page(brands) },
      'GET /api/competitors/compare': { body: [{ ...chanel, activity: [] }] },
    })
    await userEvent.click(await screen.findByRole('checkbox', { name: 'Compare Chanel' }))

    expect(await screen.findByText(/No mentions collected in this period for Chanel/)).toBeInTheDocument()
    expect(screen.queryByRole('figure')).not.toBeInTheDocument()
  })
})
