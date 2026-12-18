import axios, {
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from 'axios'
import { ElMessage } from 'element-plus'

import type { ApiResponse, LoginResult } from '../types/auth'

export const TOKEN_KEY = 'home-school-access-token'
export const REFRESH_TOKEN_KEY = 'home-school-refresh-token'

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
}

let refreshPromise: Promise<LoginResult> | null = null

const client = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
})

client.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

function clearStoredSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
  if (!window.location.pathname.startsWith('/login')) {
    window.dispatchEvent(new CustomEvent('auth:unauthorized'))
  }
}

async function refreshSession() {
  const refreshToken = localStorage.getItem(REFRESH_TOKEN_KEY)
  if (!refreshToken) {
    throw new Error('缺少刷新令牌')
  }
  const response = await client.post<ApiResponse<LoginResult>>('/auth/refresh', {
    refreshToken,
  })
  const result = response.data.data
  localStorage.setItem(TOKEN_KEY, result.token)
  localStorage.setItem(REFRESH_TOKEN_KEY, result.refreshToken)
  window.dispatchEvent(
    new CustomEvent<LoginResult>('auth:session-refreshed', { detail: result }),
  )
  return result
}

client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status as number | undefined
    const original = error.config as RetryableRequestConfig | undefined
    const isAuthEndpoint =
      original?.url === '/auth/login' ||
      original?.url === '/auth/refresh' ||
      original?.url === '/auth/logout'

    if (
      status === 401 &&
      original &&
      !original._retry &&
      !isAuthEndpoint &&
      localStorage.getItem(REFRESH_TOKEN_KEY)
    ) {
      original._retry = true
      try {
        if (!refreshPromise) {
          refreshPromise = refreshSession().finally(() => {
            refreshPromise = null
          })
        }
        const session = await refreshPromise
        original.headers.Authorization = `Bearer ${session.token}`
        return client.request(original)
      } catch (refreshError) {
        clearStoredSession()
        return Promise.reject(refreshError)
      }
    }

    const message =
      error.response?.data?.message ??
      (status ? `请求失败（${status}）` : '网络连接失败，请确认后端服务已启动')

    if (status === 401) {
      clearStoredSession()
    }

    ElMessage.error(message)
    return Promise.reject(error)
  },
)

export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await client.request<ApiResponse<T>>({
    ...config,
    url: config.url,
  })
  return response.data.data
}

export async function downloadAuthenticated(
  url: string,
  fallbackName: string,
  params?: Record<string, unknown>,
) {
  const response = await client.get<Blob>(url, {
    responseType: 'blob',
    params,
  })
  const disposition = response.headers['content-disposition'] as string | undefined
  let filename = fallbackName
  if (disposition) {
    const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
    const plainMatch = disposition.match(/filename="?([^";]+)"?/i)
    if (utf8Match?.[1]) {
      filename = decodeURIComponent(utf8Match[1])
    } else if (plainMatch?.[1]) {
      filename = plainMatch[1]
    }
  }
  const objectUrl = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(objectUrl)
}

export async function authenticatedObjectUrl(url: string) {
  const response = await client.get<Blob>(url, { responseType: 'blob' })
  return URL.createObjectURL(response.data)
}


