import axios from 'axios'
import type { AxiosRequestConfig, AxiosResponse } from 'axios'
import { useSessionStore } from '../stores/session'

interface ApiFieldError {
  field: string
  reason: string
  message: string
}

interface ApiResponse<T> {
  code: string
  message: string
  data: T
  errors: ApiFieldError[]
}

interface CsrfTokenResponse {
  csrfToken: string
}

const client = axios.create({
  baseURL: '/api',
  timeout: 15000,
  allowAbsoluteUrls: false,
  withXSRFToken: false,
})

const safeMethods = new Set(['get', 'head', 'options'])
// 复用同一个 Promise，让并发写请求使用同一套 CSRF 凭证。
let csrfTokenRequest: Promise<string> | undefined

export function resetCsrfToken() {
  csrfTokenRequest = undefined
}

export function initializeCsrfToken(): Promise<string> {
  if (csrfTokenRequest) {
    return csrfTokenRequest
  }

  const request = requestApi<CsrfTokenResponse>({ url: '/csrf-token' }).then((data) => {
    if (typeof data?.csrfToken !== 'string' || !data.csrfToken) {
      throw new Error('服务未返回有效的安全凭证')
    }
    return data.csrfToken
  }).catch((error) => {
    // 只清除失败请求自己的缓存，避免覆盖期间已发起的新请求。
    if (csrfTokenRequest === request) {
      resetCsrfToken()
    }
    throw error
  })

  csrfTokenRequest = request
  return request
}

client.interceptors.request.use(async (config) => {
  if (!safeMethods.has(config.method ?? 'get')) {
    config.headers.set('X-CSRF-Token', await initializeCsrfToken())
  }
  return config
})

client.interceptors.response.use(undefined, async (error: unknown) => {
  if (axios.isAxiosError(error) && error.response?.data instanceof Blob
    && String(error.response.headers['content-type']).startsWith('application/json')) {
    // 下载请求使用 Blob 接收响应，先还原 JSON 错误以复用会话与提示逻辑。
    try {
      error.response.data = JSON.parse(await error.response.data.text())
    } catch {
      // 响应不完整时保留原始错误，由调用方展示通用提示。
    }
  }
  const code = getApiError(error)?.data?.code
  if (code === 'AUTH_REQUIRED') {
    useSessionStore().clear()
    resetCsrfToken()
  }
  if (code === 'CSRF_INVALID') {
    resetCsrfToken()
  }
  return Promise.reject(error)
})

export function getApiError(error: unknown): AxiosResponse<ApiResponse<null>> | undefined {
  return axios.isAxiosError<ApiResponse<null>>(error) ? error.response : undefined
}

// 统一解包 JSON 响应，底层客户端仍可返回用于下载的完整响应。
export async function requestApi<T, Payload = never>(config: AxiosRequestConfig<Payload>): Promise<T> {
  const { data } = await client.request<ApiResponse<T>, AxiosResponse<ApiResponse<T>>, Payload>(config)
  if (data?.code !== 'OK') {
    throw new Error('服务返回了非预期响应')
  }
  return data.data
}

export { client }
