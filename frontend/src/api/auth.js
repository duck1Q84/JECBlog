import client from './client'
export const login = (data) => client.post('/auth/login', data).then(r => r.data)

export const register = (data) => client.post('/auth/register', data).then(r => r.data)
export const requestPasswordReset = (email) => client.post('/auth/password-reset/request', { email })
export const verifyPasswordReset = (token) => client.post('/auth/password-reset/verify', { token })
export const confirmPasswordReset = (token, password) => client.post('/auth/password-reset/confirm', { token, password })
