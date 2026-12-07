import client from './client'
const base = kind => kind === 'tag' ? '/admin/tags' : '/admin/categories'
export const getAdminClassifications = (kind, params) => client.get(base(kind), { params }).then(r => r.data)
export const getAdminClassification = (kind, id) => client.get(base(kind) + '/' + id).then(r => r.data)
export const createAdminClassification = (kind, body) => client.post(base(kind), body).then(r => r.data)
export const updateAdminClassification = (kind, id, body) => client.put(base(kind) + '/' + id, body).then(r => r.data)
export const deleteAdminClassification = (kind, id) => client.delete(base(kind) + '/' + id)
