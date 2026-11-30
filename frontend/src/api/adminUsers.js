import client from './client'
export const getAdminUsers = params => client.get('/admin/users', { params }).then(r => r.data)
export const getAdminUser = id => client.get('/admin/users/' + id).then(r => r.data)
export const updateUserRole = (id, role) => client.patch('/admin/users/' + id + '/role', { role }).then(r => r.data)
export const updateUserStatus = (id, enabled) => client.patch('/admin/users/' + id + '/status', { enabled }).then(r => r.data)
