import { useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react'

import { api, configureAuth } from '../api/client'
import type { LoginRequest, RegisterRequest, TokenResponse } from '../api/types'

interface AuthState {
  token: string | null
  login: (request: LoginRequest) => Promise<void>
  register: (request: RegisterRequest) => Promise<void>
  logout: () => void
}

const AuthContext = createContext<AuthState | null>(null)

/**
 * Keeps the JWT in memory only (requirements section 11), so it is never readable from storage by injected
 * scripts. The cost is that a page refresh logs the user out until refresh tokens or an httpOnly cookie exist.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(null)
  const tokenRef = useRef<string | null>(null)
  const queryClient = useQueryClient()

  const setAndRemember = useCallback(
    (value: string | null) => {
      tokenRef.current = value
      setToken(value)
      if (value === null) queryClient.clear()
    },
    [queryClient],
  )

  // Configure synchronously so the very first request after login already has the token.
  configureAuth({ getToken: () => tokenRef.current, onUnauthorized: () => setAndRemember(null) })

  const login = useCallback(
    async (request: LoginRequest) => {
      const response = await api<TokenResponse>('/api/auth/login', { method: 'POST', body: JSON.stringify(request) })
      setAndRemember(response.accessToken ?? null)
    },
    [setAndRemember],
  )

  const register = useCallback(
    async (request: RegisterRequest) => {
      const response = await api<TokenResponse>('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify(request),
      })
      setAndRemember(response.accessToken ?? null)
    },
    [setAndRemember],
  )

  const logout = useCallback(() => setAndRemember(null), [setAndRemember])

  const value = useMemo(() => ({ token, login, register, logout }), [token, login, register, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
