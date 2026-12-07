import client from './client'
export function uploadImage(file) {
  const body = new FormData()
  body.append('file', file)
  return client.post('/images', body, { timeout: 30000 }).then(r => r.data)
}
