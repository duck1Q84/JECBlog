import axios from 'axios'

// One shared instance. Authentication handlers are installed after Pinia and router exist.
const client = axios.create({ baseURL: '/api', timeout: 10000 })
export function configureAuthentication(auth, onUnauthorized) {
  client.interceptors.request.use(config => {
    if (auth.token && config.url !== '/auth/login') config.headers.Authorization = 'Bearer ' + auth.token
    return config
  })
  client.interceptors.response.use(response => response, error => {
    if (error.response?.status === 401 && error.config?.url !== '/auth/login') {
      auth.clear()
      onUnauthorized()
    }
    return Promise.reject(error)
  })
}
export function errorMessage(error) {
  if (!error.response) return '无法连接服务器，请稍后重试。'
  if (error.response.status === 401) return '登录已失效，请重新登录。'
  const fields = error.response.data?.fieldErrors
  return fields && Object.keys(fields).length
    ? Object.values(fields).join('；')
    : error.response.data?.message || '请求失败，请稍后重试。'
}
export default client
