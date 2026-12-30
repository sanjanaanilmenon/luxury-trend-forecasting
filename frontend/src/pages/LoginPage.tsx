import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'

import { useAuth } from '../auth/AuthContext'
import { SlowServerHint } from '../components/Loading'
import { describeError } from '../lib/errors'

type Mode = 'login' | 'register'

export function LoginPage() {
  const { token, login, register } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const [mode, setMode] = useState<Mode>('login')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (token) return <Navigate to={from} replace />

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await (mode === 'login' ? login({ email, password }) : register({ email, password }))
      navigate(from, { replace: true })
    } catch (e) {
      setError(e instanceof Error ? describeError(e) : 'Something went wrong')
    } finally {
      setSubmitting(false)
    }
  }

  const isLogin = mode === 'login'
  return (
    <div className="flex min-h-screen items-center justify-center bg-stone-50 px-4">
      <form onSubmit={handleSubmit} className="w-full max-w-sm space-y-4 rounded-lg bg-white p-6 shadow-sm">
        <h1 className="font-serif text-2xl">{isLogin ? 'Sign in' : 'Create an account'}</h1>

        <label className="block text-sm">
          Email
          <input
            type="email"
            required
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            className="mt-1 w-full rounded-md border border-stone-300 px-3 py-2"
          />
        </label>
        <label className="block text-sm">
          Password
          <input
            type="password"
            required
            minLength={isLogin ? undefined : 8}
            autoComplete={isLogin ? 'current-password' : 'new-password'}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="mt-1 w-full rounded-md border border-stone-300 px-3 py-2"
          />
        </label>

        {error && (
          <p role="alert" className="text-sm text-red-700">
            {error}
          </p>
        )}

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-md bg-stone-900 py-2 text-white disabled:opacity-50"
        >
          {submitting ? 'Please wait…' : isLogin ? 'Sign in' : 'Register'}
        </button>
        {submitting && <SlowServerHint />}

        <button
          type="button"
          onClick={() => {
            setMode(isLogin ? 'register' : 'login')
            setError(null)
          }}
          className="w-full text-sm text-stone-500 hover:text-stone-900"
        >
          {isLogin ? 'No account? Register' : 'Have an account? Sign in'}
        </button>
      </form>
    </div>
  )
}
