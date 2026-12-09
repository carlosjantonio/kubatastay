import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { apiGet, apiPost, getToken, setToken } from '../../shared/api/client'
import type { AuthResponse, RegisterInput, User } from './types'

interface AuthState {
  user: User | null
  loading: boolean
  login: (identifier: string, password: string) => Promise<User>
  register: (input: RegisterInput) => Promise<User>
  logout: () => void
  refresh: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(() => getToken() !== null)

  const refresh = useCallback(async () => {
    try {
      setUser(await apiGet<User>('/api/v1/me'))
    } catch {
      setToken(null)
      setUser(null)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    if (getToken()) void refresh()
  }, [refresh])

  const accept = (response: AuthResponse) => {
    setToken(response.accessToken)
    setUser(response.user)
    return response.user
  }

  const value = useMemo<AuthState>(
    () => ({
      user,
      loading,
      login: async (identifier, password) =>
        accept(await apiPost<AuthResponse>('/api/v1/auth/login', { identifier, password })),
      register: async (input) => accept(await apiPost<AuthResponse>('/api/v1/auth/register', input)),
      logout: () => {
        setToken(null)
        setUser(null)
      },
      refresh,
    }),
    [user, loading, refresh],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
