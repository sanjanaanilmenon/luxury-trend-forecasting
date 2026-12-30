// Thin fetch wrapper: adds the JWT, parses JSON, and turns RFC 9457 problem details into ApiError.

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? ''

export class ApiError extends Error {
  readonly status: number
  /** From the Retry-After header. Null when absent, or when CORS hides the header from scripts. */
  readonly retryAfterSeconds: number | null

  constructor(status: number, message: string, retryAfterSeconds: number | null = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.retryAfterSeconds = retryAfterSeconds
  }
}

let getToken: () => string | null = () => null
let onUnauthorized: () => void = () => {}

/** Called once by AuthProvider so every request carries the current token. */
export function configureAuth(options: { getToken: () => string | null; onUnauthorized: () => void }) {
  getToken = options.getToken
  onUnauthorized = options.onUnauthorized
}

/** Requests JSON. */
export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await request(path, init)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

/** Requests a binary file, such as a PDF. Failures are the same ApiError as for JSON requests. */
export async function apiBlob(path: string, init: RequestInit = {}): Promise<Blob> {
  const response = await request(path, init)
  return response.blob()
}

async function request(path: string, init: RequestInit): Promise<Response> {
  const headers = new Headers(init.headers)
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (init.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  let response: Response
  try {
    response = await fetch(`${BASE_URL}${path}`, { ...init, headers })
  } catch (cause) {
    // fetch rejects with "Failed to fetch" and the like, which tells a user nothing.
    throw new Error('Could not reach the server. Check your connection, or try again in a minute.', { cause })
  }

  if (response.status === 401 && token) {
    // Token expired or was rejected: drop it so the route guard sends the user to login.
    onUnauthorized()
  }
  if (!response.ok) {
    throw new ApiError(response.status, await errorMessage(response), retryAfter(response))
  }
  return response
}

async function errorMessage(response: Response): Promise<string> {
  try {
    const problem = (await response.json()) as { detail?: string; title?: string }
    return problem.detail ?? problem.title ?? fallbackMessage(response.status)
  } catch {
    return fallbackMessage(response.status)
  }
}

/** For errors without problem details, which come from the host in front of the backend rather than the backend. */
function fallbackMessage(status: number): string {
  if (status === 429) return 'Too many requests.'
  if (status === 502 || status === 503 || status === 504) {
    return 'The server is not responding. It may still be waking up, so try again in a minute.'
  }
  return `Request failed (${status})`
}

/** Retry-After is either a number of seconds or an HTTP date. */
function retryAfter(response: Response): number | null {
  const value = response.headers.get('Retry-After')?.trim()
  if (!value) return null
  const seconds = /^\d+$/.test(value) ? Number(value) : (Date.parse(value) - Date.now()) / 1000
  return Number.isFinite(seconds) ? Math.max(0, Math.ceil(seconds)) : null
}

/** Builds a query string, skipping empty values. */
export function query(params: Record<string, string | number | undefined | null>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') search.set(key, String(value))
  }
  const s = search.toString()
  return s ? `?${s}` : ''
}
