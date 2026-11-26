import client from './client'
const path = id => '/articles/' + encodeURIComponent(id) + '/comments'
export const getComments = id => client.get(path(id)).then(r => r.data)
export const postComment = (id, data) => client.post(path(id), data).then(r => r.data)
export const deleteComment = id => client.delete('/comments/' + encodeURIComponent(id))
