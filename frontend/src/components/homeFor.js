/** The dashboard path for a user's role. */
export function homeFor(user) {
  return user?.role === 'ADMIN' ? '/admin' : '/dashboard'
}
