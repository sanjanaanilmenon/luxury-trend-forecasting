import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'

import { RequireAuth } from './auth/RequireAuth'
import { Layout } from './components/Layout'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { ReportsPage } from './pages/ReportsPage'

// Loaded on demand so the charting and markdown libraries stay out of the login and dashboard bundle.
const TrendDetailPage = lazy(() => import('./pages/TrendDetailPage'))
const ReportPage = lazy(() => import('./pages/ReportPage'))

const pageFallback = (
  <p role="status" className="py-8 text-center text-stone-500">
    Loading…
  </p>
)

/** The app's route table; shared by App and the tests so they cannot drift apart. */
export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<RequireAuth />}>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
          <Route
            path="trends/:id"
            element={
              <Suspense fallback={pageFallback}>
                <TrendDetailPage />
              </Suspense>
            }
          />
          <Route path="reports" element={<ReportsPage />} />
          <Route
            path="reports/:id"
            element={
              <Suspense fallback={pageFallback}>
                <ReportPage />
              </Suspense>
            }
          />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
