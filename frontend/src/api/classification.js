import client from './client'
export const getCategories = () => client.get('/categories').then(r => r.data)
export const getTags = () => client.get('/tags', { params: { sort: 'usage' } }).then(r => r.data)
