import api from './client'

export const authApi = {
  register: (data) => api.post('/auth/register', data).then((r) => r.data),
  login: (data) => api.post('/auth/login', data).then((r) => r.data),
  me: () => api.get('/me').then((r) => r.data),
}

export const userApi = {
  resource: () => api.get('/user/resource').then((r) => r.data),
}

export const adminApi = {
  users: () => api.get('/admin/users').then((r) => r.data),
  grant: (id, reason) => api.put(`/admin/users/${id}/grant`, { reason }).then((r) => r.data),
  revoke: (id, reason) => api.put(`/admin/users/${id}/revoke`, { reason }).then((r) => r.data),
  history: (userId) =>
    api.get('/admin/history', { params: userId ? { userId } : {} }).then((r) => r.data),
}
