import client from './client'
export const getArticle = (id) => client.get('/articles/' + encodeURIComponent(id)).then(r => r.data)
export const deleteArticle = (id) => client.delete('/articles/' + encodeURIComponent(id))
export const updateArticle = (id, data) => client.put('/articles/' + encodeURIComponent(id), data).then(r => r.data)
export const searchPublicArticles = (state) => {
  const params = new URLSearchParams({ publicOnly: 'true', sort: state.sort, page: String(state.page), size: '10' })
  if (state.q) params.set('q', state.q)
  if (state.category) params.set('category', state.category)
  state.tags.forEach(tag => params.append('tag', tag))
  return client.get('/articles/search', { params }).then(r => r.data)
}

export const createArticle = (data) => client.post('/articles', data).then(r => r.data)
export const getArticleRanking = (period) => client.get('/articles/ranking', { params: { period } }).then(r => r.data)
