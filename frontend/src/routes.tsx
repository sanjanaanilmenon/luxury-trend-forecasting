import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'

import { RequireAuth } from './auth/RequireAuth'
import { ErrorBoundary } from './components/ErrorBoundary'
import { Layout } from './components/Layout'
import { Loading } from './components/Loading'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { ReportsPage } from './pages/ReportsPage'

// Loaded on demand so the charting and markdown libraries stay out of the main bundle.
const TrendDetailPage = lazy(() => import('./pages/TrendDetailPage'))
const CompetitorsPage = lazy(() => import('./pages/CompetitorsPage'))
const ReportPage = lazy(() => import('./pages/ReportPage'))

/** The name keys the error boundary, so an error on one page does not carry over to the next. */
function lazyPage(name: string, page: ReactNode) {
  return (
    <ErrorBoundary key={name}>
      <Suspense fallback={<Loading />}>{page}</Suspense>
    </ErrorBoundary>
  )
}

/** The app's route table; shared by App and the tests so they cannot drift apart. */
export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
          <Route path="trends/:id" element={lazyPage('trend', <TrendDetailPage />)} />
          <Route path="competitors" element={lazyPage('competitors', <CompetitorsPage />)} />
          <Route path="reports" element={<ReportsPage />} />
          <Route path="reports/:id" element={lazyPage('report', <ReportPage />)} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
