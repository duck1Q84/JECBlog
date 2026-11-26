import client from './client'
export const getCategories = () => client.get('/categories').then(r => r.data)
export const getTags = () => client.get('/tags', { params: { sort: 'usage' } }).then(r => r.data)

export const getEditorTags = () => client.get('/tags', { params: { q: '' } }).then(r => r.data)

export const searchTags = (q, signal) => client.get('/tags', { params: { q }, signal }).then(r => r.data)
export const createTag = name => client.post('/tags', { name }).then(r => r.data)
