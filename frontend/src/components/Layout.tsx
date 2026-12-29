import { NavLink, Outlet } from 'react-router-dom'

import { useAuth } from '../auth/AuthContext'

const navItems = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/competitors', label: 'Competitors', end: false },
  { to: '/reports', label: 'Reports', end: false },
]

export function Layout() {
  const { logout } = useAuth()
  return (
    <div className="min-h-screen bg-stone-50 text-stone-900">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:rounded-md focus:bg-white focus:px-3 focus:py-2"
      >
        Skip to content
      </a>
      <header className="border-b border-stone-200 bg-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-6 gap-y-2 px-4 py-3">
          <span className="font-serif text-lg tracking-wide">Luxury Trend Forecast</span>
          <nav aria-label="Main" className="order-last flex w-full gap-4 text-sm sm:order-none sm:w-auto">
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) => (isActive ? 'font-semibold' : 'text-stone-500 hover:text-stone-900')}
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
          <button type="button" onClick={logout} className="ml-auto text-sm text-stone-500 hover:text-stone-900">
            Sign out
          </button>
        </div>
      </header>
      <main id="main" tabIndex={-1} className="outline-none mx-auto max-w-6xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  )
}
