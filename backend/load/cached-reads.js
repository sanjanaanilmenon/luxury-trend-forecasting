// Load test for cached reads (docs/requirements.md section 14: under 500 ms). How to run it: backend/README.md.
import http from 'k6/http'
import { check, sleep } from 'k6'

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '')
const REGION = __ENV.REGION || 'US'

export const options = {
  stages: [
    { duration: '30s', target: Number(__ENV.VUS || 20) },
    { duration: '1m', target: Number(__ENV.VUS || 20) },
    { duration: '10s', target: 0 },
  ],
  thresholds: {
    'http_req_duration{kind:cached}': ['p(95)<500'],
    'http_req_failed{kind:cached}': ['rate<0.01'],
  },
}

// Registers a throwaway user and fills the caches, so only cached reads are measured.
export function setup() {
  const email = `load-${Date.now()}@example.com`
  const password = `load-${Math.random().toString(36).slice(2)}-${Date.now()}`
  const registered = http.post(`${BASE_URL}/api/auth/register`, JSON.stringify({ email, password }), {
    headers: { 'Content-Type': 'application/json' },
  })
  if (registered.status !== 201) {
    throw new Error(`Could not register a test user: HTTP ${registered.status}`)
  }
  const token = registered.json('accessToken')
  const warmUp = http.get(`${BASE_URL}/api/trends?region=${REGION}`, { headers: { Authorization: `Bearer ${token}` } })
  if (warmUp.status !== 200 || warmUp.json('regionStatus.state') !== 'READY') {
    throw new Error(`Region ${REGION} has no data yet; run an ingestion first`)
  }
  return { token }
}

export default function ({ token }) {
  const params = { headers: { Authorization: `Bearer ${token}` }, tags: { kind: 'cached' } }
  const responses = http.batch([
    ['GET', `${BASE_URL}/api/trends?region=${REGION}`, null, params],
    ['GET', `${BASE_URL}/api/regions`, null, params],
  ])
  responses.forEach((response) => check(response, { 'status is 200': (r) => r.status === 200 }))
  sleep(1)
}
