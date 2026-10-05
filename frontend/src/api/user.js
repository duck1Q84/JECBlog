import client from './client'
export const getMyProfile = () => client.get('/users/me').then(r => r.data)
export const updateMyProfile = (data) => client.put('/users/me', data).then(r => r.data)
export const getMyArticles = (params) => client.get('/users/me/articles', { params }).then(r => r.data)
