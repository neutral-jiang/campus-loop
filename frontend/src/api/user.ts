import http from './http'
import type { PageResult } from './types'

export type UserStatus = 'ACTIVE' | 'DISABLED'

export interface AdminUserVO {
  id: string
  username: string
  nickname: string
  role: 'USER' | 'MERCHANT'
  status: UserStatus
  createdAt: string
  updatedAt: string
}

export interface AdminUserUpdateReq {
  nickname?: string
  status?: UserStatus
}

export interface AdminUserQuery {
  keyword?: string
  role?: string
  status?: string
  page: number
  pageSize: number
}

export function listUsers(params: AdminUserQuery): Promise<PageResult<AdminUserVO>> {
  return http.get('/admin/users', { params }) as unknown as Promise<PageResult<AdminUserVO>>
}

export function getUser(id: string): Promise<AdminUserVO> {
  return http.get(`/admin/users/${id}`) as unknown as Promise<AdminUserVO>
}

export function updateUser(id: string, payload: AdminUserUpdateReq): Promise<AdminUserVO> {
  return http.put(`/admin/users/${id}`, payload) as unknown as Promise<AdminUserVO>
}
