import axios from 'axios'
import { useSessionStore } from '../stores/session'

const client = axios.create({
  baseURL: '/api',
  timeout: 15000,
  allowAbsoluteUrls: false,
  withXSRFToken: false,
})

const safeMethods = new Set(['get', 'head', 'options'])
let csrfTokenRequest

export function resetCsrfToken() {
  csrfTokenRequest = undefined
}

export function initializeCsrfToken() {
  if (csrfTokenRequest) {
    return csrfTokenRequest
  }

  const request = client.get('/csrf-token').then(({ data }) => {
    if (typeof data?.csrfToken !== 'string' || !data.csrfToken) {
      throw new Error('服务未返回有效的安全凭证')
    }
    return data.csrfToken
  }).catch((error) => {
    if (csrfTokenRequest === request) {
      resetCsrfToken()
    }
    throw error
  })

  csrfTokenRequest = request
  return request
}

client.interceptors.request.use(async (config) => {
  if (!safeMethods.has(config.method)) {
    config.headers.set('X-CSRF-Token', await initializeCsrfToken())
  }
  return config
})

client.interceptors.response.use((response) => {
  if (response.config.responseType === 'blob') {
    return response
  }
  if (response.data?.code !== 'OK') {
    throw new Error('服务返回了非预期响应')
  }
  return response.data
}, (error) => {
  const code = error.response?.data?.code
  if (code === 'AUTH_REQUIRED') {
    useSessionStore().clear()
    resetCsrfToken()
  }
  if (code === 'CSRF_INVALID') {
    resetCsrfToken()
  }
  return Promise.reject(error)
})

export { client }
