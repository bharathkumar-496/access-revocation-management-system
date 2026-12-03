import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../context/AuthContext'
import { userApi } from '../api/endpoints'
import { errorMessage } from '../api/client'
import StatusBadge from '../components/StatusBadge'

const HELP = {
  ACTIVE: 'Your access is active. You can open the protected resource below.',
  NOT_GRANTED: 'Your account is waiting for an admin to grant access.',
  REVOKED: 'Your access has been revoked. Only an admin can restore it.',
}

export default function UserDashboard() {
  const { user, refresh } = useAuth()
  const [resource, setResource] = useState(null)
  const [denied, setDenied] = useState('')
  const [loading, setLoading] = useState(false)

  // Always ask the server: it checks the status in the database on every request.
  const load = useCallback(async () => {
    setLoading(true)
    setDenied('')
    setResource(null)
    try {
      await refresh()
      setResource(await userApi.resource())
    } catch (err) {
      setDenied(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }, [refresh])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div className="stack">
      <div className="card">
        <h1>Hello, {user.name}</h1>
        <p>
          Access status: <StatusBadge status={user.accessStatus} />
        </p>
        <p className="muted">{HELP[user.accessStatus]}</p>
      </div>

      <div className="card">
        <div className="row-between">
          <h2>Protected resource</h2>
          <button className="btn btn-light" onClick={load} disabled={loading}>
            {loading ? 'Checking…' : 'Refresh'}
          </button>
        </div>
        {resource && (
          <div className="resource">
            <h3>{resource.title}</h3>
            <p>{resource.content}</p>
          </div>
        )}
        {denied && <p className="error">Access denied: {denied}</p>}
      </div>
    </div>
  )
}
