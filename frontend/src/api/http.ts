import axios, { type AxiosInstance, type AxiosResponse } from 'axios'
import { useAuthStore } from '@/stores/auth'
import { ElMessage } from 'element-plus'

// 统一响应结构（与接口约定 5.2 一致）
export interface ApiResponse<T = unknown> {
  code: number
  message: string
  data: T
}

const http: AxiosInstance = axios.create({
  baseURL: '/api/v1',
  timeout: 10000,
})

// 请求拦截：注入 Bearer Token
http.interceptors.request.use((config) => {
  const auth = useAuthStore()
  if (auth.token) {
    config.headers.Authorization = `Bearer ${auth.token}`
  }
  return config
})

// 响应拦截：拆包统一响应；401 清登录态跳登录；统一错误提示
http.interceptors.response.use(
  (resp: AxiosResponse<ApiResponse>) => {
    const body = resp.data
    if (body.code === 0) {
      return body.data as never
    }
    ElMessage.error(body.message || '请求失败')
    return Promise.reject(new Error(body.message))
  },
  (error) => {
    const auth = useAuthStore()
    const status = error.response?.status
    // 403/其他错误优先显示后端返回的 message，后端没给再用兜底文案
    const backendMessage: string | undefined = error.response?.data?.message
    const fallback =
      status === 403 ? '无权限执行该操作' : '网络异常，请稍后重试'
    const message = backendMessage || fallback

    if (status === 401) {
      auth.logout()
      window.location.href = '/login'
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  },
)

// 带泛型解包的请求方法封装：拦截器已返回 data，调用方直接拿到业务类型 T。
// 保留 axios 原生 http 实例供特殊场景使用。
export interface HttpClient {
  get<T = unknown>(url: string, config?: Record<string, unknown>): Promise<T>
  post<T = unknown>(url: string, data?: unknown, config?: Record<string, unknown>): Promise<T>
  put<T = unknown>(url: string, data?: unknown, config?: Record<string, unknown>): Promise<T>
  delete<T = unknown>(url: string, config?: Record<string, unknown>): Promise<T>
}

const httpClient = http as unknown as HttpClient
export default httpClient
