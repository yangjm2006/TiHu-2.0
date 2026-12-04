import axios, { type AxiosRequestConfig } from 'axios'

interface ApiResponse<T> {
  code: number
  message?: string
  data: T
}

type JsonSource = { source: string }

const client = axios.create({
  baseURL: '/api',
  timeout: 10_000,
  transformResponse: [(body: unknown) => {
    if (typeof body !== 'string' || !body.trim()) return body

    // TiHu 1.0 can serialize Snowflake IDs as JSON numbers beyond 2^53.
    try {
      return JSON.parse(body, (_key: string, value: unknown, context?: JsonSource) => {
        if (typeof value === 'number' && Number.isInteger(value) && !Number.isSafeInteger(value)) {
          if (!context || !/^-?\d+$/.test(context.source)) {
            throw new Error('当前浏览器无法读取后端的大整数，请更新浏览器。')
          }
          return context.source
        }
        return value
      })
    } catch (error) {
      if (error instanceof SyntaxError) return null
      throw error
    }
  }],
})

export class ApiError extends Error {
  constructor(public readonly code: number, message: string) {
    super(message)
  }
}

let token = ''
let onUnauthorized: (() => void) | undefined

export function configureSession(nextToken: string, unauthorized: () => void) {
  token = nextToken
  onUnauthorized = unauthorized
}

export async function request<T>(url: string, config: AxiosRequestConfig = {}, authenticated = false): Promise<T> {
  const requestToken = authenticated ? token : ''
  try {
    const { data } = await client.request<ApiResponse<T>>({
      ...config,
      url,
      headers: requestToken ? { ...config.headers, Authorization: requestToken } : config.headers,
    })
    if (typeof data?.code !== 'number') throw new Error('服务器返回了无法读取的数据。')
    if (data.code !== 200) throw new ApiError(data.code, data.message || '请求失败。')
    return data.data
  } catch (error) {
    const code = error instanceof ApiError ? error.code : axios.isAxiosError(error) ? error.response?.status : undefined
    // TiHu 1.0 returns a business 401 for an incorrect old password.
    const incorrectPassword = error instanceof ApiError && error.message === '旧密码错误'
    if (code === 401 && !incorrectPassword && requestToken && token === requestToken) onUnauthorized?.()
    throw error
  }
}

export async function requestData<T>(url: string, config?: AxiosRequestConfig, authenticated = false): Promise<T> {
  const data = await request<T>(url, config, authenticated)
  if (data == null) throw new Error('服务器返回了空数据。')
  return data
}

export async function subscribeToUpdates(url: string, signal: AbortSignal, onUpdate: (event: string) => void) {
  const response = await fetch(`/api${url}`, {
    headers: { Authorization: token },
    signal,
  })
  if (!response.ok || !response.headers.get('content-type')?.startsWith('text/event-stream') || !response.body) {
    // The normal inbox request handles expired sessions through the shared 401 handler.
    throw new Error('无法连接私信更新服务。')
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let pending = ''
  try {
    while (!signal.aborted) {
      const { value, done } = await reader.read()
      if (done) return
      pending += decoder.decode(value, { stream: true })
      const lines = pending.split('\n')
      pending = lines.pop() ?? ''
      for (const line of lines) {
        if (line.startsWith('data:')) onUpdate(line.slice(5).trim())
      }
    }
  } finally {
    reader.releaseLock()
  }
}

export function requestError(error: unknown): string {
  if (axios.isAxiosError<ApiResponse<unknown>>(error)) {
    return error.response?.data?.message || '暂时无法连接 TiHu 服务，请稍后重试。'
  }
  return error instanceof Error ? error.message : '请求失败，请重试。'
}
