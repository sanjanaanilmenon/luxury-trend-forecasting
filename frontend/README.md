# Frontend

React + TypeScript + Vite dashboard for the luxury trend forecasting backend. Stack per requirements section 11: React Router, TanStack Query, Recharts, Tailwind CSS, Vitest + React Testing Library.

## Run locally

Start the backend with mock data (from `backend/`, needs Docker):

```
./mvnw spring-boot:test-run
```

Then from `frontend/`:

```
npm install
npm run dev        # http://localhost:5173, /api is proxied to localhost:8080
npm test           # Vitest
npm run build      # typecheck + production build
npm run lint       # oxlint
npm run gen:api    # regenerate API types from the running backend's OpenAPI spec
```

## Layout

- `src/api/`: `client.ts` (fetch wrapper: JWT header, JSON and file downloads, problem-details errors, `Retry-After`, 401 → sign out), `types.ts` (API types), `trends.ts`, `competitors.ts` and `reports.ts` (TanStack Query hooks)
- `src/auth/`: `AuthContext` (JWT kept in memory only) and the `RequireAuth` route guard
- `src/components/`: `Layout` (header and nav), `QueryState` (loading / error / empty states), `ErrorBoundary`, region picker and notices, charts
- `src/lib/`: formatting, error messages, score breakdown, mention data
- `src/pages/`: `LoginPage` (sign in and register), `DashboardPage` (top trends as chart and list, region and category filters), `TrendDetailPage` (search interest, score history, score breakdown, articles), `CompetitorsPage` (track brands, compare mentions, spikes), `ReportsPage` (start a report), `ReportPage` (polls until ready, then shows it and offers the PDF)
- `src/test/render.tsx`: `renderWithProviders`, `mockFetch` and `signIn` for tests

## Behaviour worth knowing

- **Refreshing**: an open dashboard refetches every 15 minutes. If a refresh fails, the data on screen stays, with a note.
- **Regions**: the dashboard offers every country. One without data is fetched on demand: the page polls every 4 seconds for up to 3 minutes, then offers "Check again". Reports only offer regions that already have data.
- **Slow starts**: after 3 seconds of loading, the page explains that the server may be waking up.
- **Rate limits**: a 429 shows when to try again if `Retry-After` is readable. For a frontend on another origin, the backend has to expose that header (`Access-Control-Expose-Headers: Retry-After`); otherwise the message is general.

## Configuration

`VITE_API_BASE_URL` sets the backend URL for production builds (see `.env.example`). Leave it unset in dev.

## Deployment

`vercel.json` holds the settings for Vercel, with `frontend/` as the project's root directory: the single-page-app rewrite, caching for hashed assets, and security headers. The file is static and cannot read `VITE_API_BASE_URL`, so the Content Security Policy allows API calls to any `https:` origin. Once the backend's URL is fixed, replace `https:` in `connect-src` with that origin.

## Notes

- `src/api/types.ts` is hand-written to match the Java DTOs for now. `npm run gen:api` writes `src/api/schema.d.ts` from springdoc; switch `types.ts` to re-export from it. The script runs `openapi-typescript` through `npx` with its own TypeScript 5, because `openapi-typescript` does not support the TypeScript 7 this project compiles with.
- Because the token lives in memory, refreshing the page signs you out. Refresh tokens or an httpOnly cookie would fix that.
