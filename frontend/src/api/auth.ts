import http from './http'
import type { Role } from '@/stores/auth'

export interface UserSelfVO {
  id: string
  username: string
  nickname: string
  role: Role
}

export interface LoginVO {
  token: string
  tokenType: string
  expiresIn: number
  user: UserSelfVO
}

export interface RegisterReq {
  username: string
  password: string
  nickname: string
  role: 'USER' | 'MERCHANT'
}

export function login(payload: { username: string; password: string }): Promise<LoginVO> {
  return http.post('/auth/login', payload) as unknown as Promise<LoginVO>
}

export function register(payload: RegisterReq): Promise<UserSelfVO> {
  return http.post('/auth/register', payload) as unknown as Promise<UserSelfVO>
}
