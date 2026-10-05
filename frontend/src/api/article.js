import client from './client'
export const getArticle = (id) => client.get('/articles/' + encodeURIComponent(id)).then(r => r.data)
export const updateArticle = (id, data) => client.put('/articles/' + encodeURIComponent(id), data).then(r => r.data)
