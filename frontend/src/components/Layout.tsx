import { NavLink, Outlet } from 'react-router-dom'

import { useAuth } from '../auth/AuthContext'

const navItems = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/reports', label: 'Reports', end: false },
]

export function Layout() {
  const { logout } = useAuth()
  return (
    <div className="min-h-screen bg-stone-50 text-stone-900">
      <header className="border-b border-stone-200 bg-white">
        <div className="mx-auto flex max-w-6xl items-center gap-6 px-4 py-3">
          <span className="font-serif text-lg tracking-wide">Luxury Trend Forecast</span>
          <nav className="flex gap-4 text-sm">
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
      <main className="mx-auto max-w-6xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  )
}
