import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { authApi } from '../api/endpoints'
import { TOKEN_KEY, setUnauthorizedHandler } from '../api/client'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY)
    setUser(null)
  }, [])

  // Re-read the profile from the server: role and status always come from the database.
  const refresh = useCallback(async () => {
    const me = await authApi.me()
    setUser(me)
    return me
  }, [])

  useEffect(() => {
    setUnauthorizedHandler(logout)
    if (!localStorage.getItem(TOKEN_KEY)) {
      setLoading(false)
      return
    }
    refresh()
      .catch(() => logout())
      .finally(() => setLoading(false))
  }, [logout, refresh])

  const login = useCallback(async (email, password) => {
    const res = await authApi.login({ email, password })
    localStorage.setItem(TOKEN_KEY, res.token)
    setUser(res.user)
    return res.user
  }, [])

  const value = useMemo(
    () => ({ user, loading, login, logout, refresh }),
    [user, loading, login, logout, refresh],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  return useContext(AuthContext)
}
