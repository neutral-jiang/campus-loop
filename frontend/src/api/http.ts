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
    const message: string = error.response?.data?.message || '网络异常，请稍后重试'

    if (status === 401) {
      auth.logout()
      window.location.href = '/login'
    } else if (status === 403) {
      ElMessage.error('无权限执行该操作')
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  },
)

export default http
