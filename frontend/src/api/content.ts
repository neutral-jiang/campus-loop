import http from './http'
import type { PageResult } from './types'

export type AnnouncementType = 'ANNOUNCEMENT' | 'NEWS'
export type AnnouncementStatus = 'DRAFT' | 'PUBLISHED'

export interface AnnouncementSummary {
  id: string
  title: string
  summary: string | null
  type: AnnouncementType
  publishedAt: string | null
}

export interface AnnouncementDetail extends AnnouncementSummary {
  content: string
  status: AnnouncementStatus
  createdAt: string
  updatedAt: string
}

export interface AnnouncementSaveReq {
  title: string
  summary?: string
  content: string
  type: AnnouncementType
}

export function listPublicAnnouncements(params: { type?: string; page: number; pageSize: number }) {
  return http.get('/announcements', { params }) as unknown as Promise<PageResult<AnnouncementSummary>>
}

export function getPublicAnnouncement(id: string): Promise<AnnouncementDetail> {
  return http.get(`/announcements/${id}`) as unknown as Promise<AnnouncementDetail>
}

export function listAdminAnnouncements(params: { status?: string; page: number; pageSize: number }) {
  return http.get('/admin/announcements', { params }) as unknown as Promise<PageResult<AnnouncementDetail>>
}

export function createAnnouncement(payload: AnnouncementSaveReq): Promise<AnnouncementDetail> {
  return http.post('/admin/announcements', payload) as unknown as Promise<AnnouncementDetail>
}

export function updateAnnouncement(id: string, payload: AnnouncementSaveReq): Promise<AnnouncementDetail> {
  return http.put(`/admin/announcements/${id}`, payload) as unknown as Promise<AnnouncementDetail>
}

export function publishAnnouncement(id: string): Promise<AnnouncementDetail> {
  return http.post(`/admin/announcements/${id}/publish`) as unknown as Promise<AnnouncementDetail>
}

export function unpublishAnnouncement(id: string): Promise<AnnouncementDetail> {
  return http.post(`/admin/announcements/${id}/unpublish`) as unknown as Promise<AnnouncementDetail>
}
