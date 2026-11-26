import client from './client'
const path = id => '/articles/' + encodeURIComponent(id) + '/likes'
export const getLikeCount = id => client.get(path(id) + '/count').then(r => r.data)
export const getMyLike = id => client.get(path(id) + '/me').then(r => r.data)
export const likeArticle = id => client.post(path(id))
export const unlikeArticle = id => client.delete(path(id))
