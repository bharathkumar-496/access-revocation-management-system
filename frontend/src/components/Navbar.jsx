import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

export default function Navbar() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  return (
    <header className="navbar">
      <Link to="/" className="brand">Access Revocation Management</Link>
      {user && (
        <div className="nav-right">
          <span className="muted">
            {user.name} · <strong>{user.role}</strong>
          </span>
          <button
            className="btn btn-light"
            onClick={() => {
              logout()
              navigate('/login')
            }}
          >
            Log out
          </button>
        </div>
      )}
    </header>
  )
}
