import { Navigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { homeFor } from './homeFor'

/** Sends visitors who are not logged in to /login, and users with the wrong role to their own dashboard. */
export default function ProtectedRoute({ role, children }) {
  const { user, loading } = useAuth()
  if (loading) return <p className="center muted">Loading…</p>
  if (!user) return <Navigate to="/login" replace />
  if (role && user.role !== role) return <Navigate to={homeFor(user)} replace />
  return children
}

