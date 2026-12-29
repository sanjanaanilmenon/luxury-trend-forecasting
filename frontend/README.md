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

- `src/api/`: `client.ts` (fetch wrapper: JWT header, problem-details errors, 401 → sign out), `types.ts` (API types), `trends.ts` and `reports.ts` (TanStack Query hooks)
- `src/auth/`: `AuthContext` (JWT kept in memory only) and the `RequireAuth` route guard
- `src/components/`: `Layout` (header and nav), `QueryState` (loading / error / empty states)
- `src/pages/`: `LoginPage` (sign in and register), `DashboardPage` (top trends with region and category filters), `TrendDetailPage`, `ReportsPage` (start a report), `ReportPage` (polls until ready, then shows it)

## Configuration

`VITE_API_BASE_URL` sets the backend URL for production builds (see `.env.example`). Leave it unset in dev.

## Notes

- `src/api/types.ts` is hand-written to match the Java DTOs for now. `npm run gen:api` writes `src/api/schema.d.ts` from springdoc; switch `types.ts` to re-export from it. The script runs `openapi-typescript` through `npx` with its own TypeScript 5, because `openapi-typescript` does not support the TypeScript 7 this project compiles with.
- Because the token lives in memory, refreshing the page signs you out. Refresh tokens or an httpOnly cookie would fix that.
