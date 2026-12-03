import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { authApi } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { homeFor } from '../components/homeFor'

export default function Register() {
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ name: '', email: '', password: '', adminCode: '' })
  const [asAdmin, setAsAdmin] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  if (user) return <Navigate to={homeFor(user)} replace />

  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    setError('')
    setBusy(true)
    try {
      await authApi.register({
        name: form.name,
        email: form.email,
        password: form.password,
        adminCode: asAdmin ? form.adminCode : undefined,
      })
      const u = await login(form.email, form.password)
      navigate(homeFor(u), { replace: true })
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="card narrow">
      <h1>Register</h1>
      <form onSubmit={submit}>
        <label>
          Name
          <input required maxLength={100} value={form.name} onChange={set('name')} />
        </label>
        <label>
          Email
          <input type="email" required autoComplete="email" value={form.email} onChange={set('email')} />
        </label>
        <label>
          Password <span className="muted">(at least 8 characters)</span>
          <input type="password" required minLength={8} maxLength={72} autoComplete="new-password"
            value={form.password} onChange={set('password')} />
        </label>
        <label className="checkbox">
          <input type="checkbox" checked={asAdmin} onChange={(e) => setAsAdmin(e.target.checked)} />
          Register as admin
        </label>
        {asAdmin && (
          <label>
            Admin signup code
            <input type="password" required value={form.adminCode} onChange={set('adminCode')} />
          </label>
        )}
        {error && <p className="error">{error}</p>}
        <button className="btn" disabled={busy}>{busy ? 'Creating account…' : 'Create account'}</button>
      </form>
      <p className="muted">Already registered? <Link to="/login">Log in</Link></p>
    </div>
  )
}
