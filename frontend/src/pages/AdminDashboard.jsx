import { useCallback, useEffect, useState } from 'react'
import { adminApi } from '../api/endpoints'
import { errorMessage } from '../api/client'
import StatusBadge from '../components/StatusBadge'

const fmt = (iso) => (iso ? new Date(iso).toLocaleString() : '')

export default function AdminDashboard() {
  const [tab, setTab] = useState('users')
  const [users, setUsers] = useState([])
  const [history, setHistory] = useState([])
  const [filterUser, setFilterUser] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busyId, setBusyId] = useState(null)

  const loadUsers = useCallback(async () => {
    try {
      setUsers(await adminApi.users())
    } catch (err) {
      setError(errorMessage(err))
    }
  }, [])

  const loadHistory = useCallback(async () => {
    try {
      setHistory(await adminApi.history(filterUser || undefined))
    } catch (err) {
      setError(errorMessage(err))
    }
  }, [filterUser])

  useEffect(() => {
    loadUsers()
  }, [loadUsers])

  useEffect(() => {
    if (tab === 'history') loadHistory()
  }, [tab, loadHistory])

  // The pending action waiting for confirmation: { user, action: 'grant' | 'revoke' }
  const [pending, setPending] = useState(null)
  const [reason, setReason] = useState('')

  function ask(user, action) {
    setPending({ user, action })
    setReason('')
    setError('')
    setNotice('')
  }

  async function confirm(e) {
    e.preventDefault()
    const { user, action } = pending
    setBusyId(user.id)
    try {
      const updated = action === 'grant'
        ? await adminApi.grant(user.id, reason)
        : await adminApi.revoke(user.id, reason)
      setUsers((list) => list.map((u) => (u.id === updated.id ? updated : u)))
      setNotice(`${updated.name}: access is now ${updated.accessStatus.replace('_', ' ').toLowerCase()}.`)
      setPending(null)
    } catch (err) {
      setError(errorMessage(err))
      loadUsers()
    } finally {
      setBusyId(null)
    }
  }

  const regularUsers = users.filter((u) => u.role === 'USER')

  return (
    <div className="card wide">
      <div className="row-between">
        <h1>Admin dashboard</h1>
        <div className="tabs">
          <button className={tab === 'users' ? 'tab active' : 'tab'} onClick={() => setTab('users')}>Users</button>
          <button className={tab === 'history' ? 'tab active' : 'tab'} onClick={() => setTab('history')}>History</button>
        </div>
      </div>
      {error && <p className="error">{error}</p>}
      {notice && <p className="notice">{notice}</p>}
      {pending && (
        <form className="confirm" onSubmit={confirm}>
          <strong>
            {pending.action === 'grant' ? 'Grant' : 'Revoke'} access for {pending.user.name} ({pending.user.email})?
          </strong>
          <input placeholder="Reason (optional)" maxLength={500} value={reason}
            onChange={(e) => setReason(e.target.value)} autoFocus />
          <div className="actions">
            <button className={pending.action === 'grant' ? 'btn btn-green' : 'btn btn-red'}
              disabled={busyId === pending.user.id}>
              Confirm {pending.action}
            </button>
            <button type="button" className="btn btn-light" onClick={() => setPending(null)}>Cancel</button>
          </div>
        </form>
      )}

      {tab === 'users' && (
        <table>
          <thead>
            <tr><th>ID</th><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Updated</th><th>Actions</th></tr>
          </thead>
          <tbody>
            {users.map((u) => (
              <tr key={u.id}>
                <td>{u.id}</td>
                <td>{u.name}</td>
                <td>{u.email}</td>
                <td>{u.role}</td>
                <td><StatusBadge status={u.accessStatus} /></td>
                <td className="muted">{fmt(u.updatedAt)}</td>
                <td>
                  {u.role === 'USER' ? (
                    <div className="actions">
                      <button className="btn btn-green" disabled={busyId === u.id || u.accessStatus === 'ACTIVE'}
                        onClick={() => ask(u, 'grant')}>Grant</button>
                      <button className="btn btn-red" disabled={busyId === u.id || u.accessStatus === 'REVOKED'}
                        onClick={() => ask(u, 'revoke')}>Revoke</button>
                    </div>
                  ) : (
                    <span className="muted">Admin</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {tab === 'history' && (
        <>
          <label className="inline">
            Filter by user{' '}
            <select value={filterUser} onChange={(e) => setFilterUser(e.target.value)}>
              <option value="">All users</option>
              {regularUsers.map((u) => (
                <option key={u.id} value={u.id}>{u.name} ({u.email})</option>
              ))}
            </select>
          </label>
          {history.length === 0 ? (
            <p className="muted">No access changes yet.</p>
          ) : (
            <table>
              <thead>
                <tr><th>When</th><th>User</th><th>Action</th><th>By admin</th><th>Reason</th></tr>
              </thead>
              <tbody>
                {history.map((h) => (
                  <tr key={h.id}>
                    <td className="muted">{fmt(h.createdAt)}</td>
                    <td>{h.userName} <span className="muted">({h.userEmail})</span></td>
                    <td><StatusBadge status={h.action === 'GRANTED' ? 'ACTIVE' : 'REVOKED'} /> {h.action}</td>
                    <td>{h.performedByName} <span className="muted">({h.performedByEmail})</span></td>
                    <td>{h.reason || <span className="muted">—</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </>
      )}
    </div>
  )
}
