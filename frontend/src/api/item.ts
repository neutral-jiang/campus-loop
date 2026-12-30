// =============================================================================
// B 域商品接口层（Issue #6）
// 公开接口（游客可访问）：列表/搜索、详情、分类
// 商家接口（MERCHANT + 有效会员）：我的商品、发布、编辑、上下架、图片上传
// 后端 Controller 路径前缀 /api/v1，由 http 实例 baseURL 提供。
// =============================================================================
import http from './http'
import type {
  Category,
  ItemQuery,
  ItemUpsertPayload,
  ItemVO,
  PageResult,
} from '@/types/item'

/** 公开：商品列表/搜索（仅 ON_SALE） */
export function fetchItems(query: ItemQuery) {
  return http.get<PageResult<ItemVO>>('/items', { params: query })
}

/** 公开：商品详情（LOCKED/SOLD/OFF_SHELF 公开访问按 404 处理） */
export function fetchItemDetail(id: string) {
  return http.get<ItemVO>(`/items/${id}`)
}

/** 公开：固定分类下拉 */
export function fetchCategories() {
  return http.get<Category[]>('/items/categories')
}

/** 商家：我的商品管理列表（本人全部状态） */
export function fetchMyItems(params: { page: number; pageSize: number; status?: string }) {
  return http.get<PageResult<ItemVO>>('/items/mine', { params })
}

/** 商家：查看本人商品详情（编辑回填，含下架/锁定/售出状态） */
export function fetchMyItem(id: string) {
  return http.get<ItemVO>(`/items/mine/${id}`)
}

/** 商家：发布商品 */
export function createItem(payload: ItemUpsertPayload) {
  return http.post<ItemVO>('/items', payload)
}

/** 商家：编辑本人商品（LOCKED/SOLD 不可编辑） */
export function updateItem(id: string, payload: ItemUpsertPayload) {
  return http.put<ItemVO>(`/items/${id}`, payload)
}

/** 商家：下架 / 重新上架（仅本人，ON_SALE ↔ OFF_SHELF） */
export function changeItemStatus(id: string, status: 'ON_SALE' | 'OFF_SHELF') {
  return http.post<ItemVO>(`/items/${id}/status`, { status })
}

/**
 * 商家：图片上传。
 * 返回相对 URL，由后端外部目录存储；前端不提交原始本地路径。
 */
export function uploadItemImage(file: File) {
  const form = new FormData()
  form.append('file', file)
  return http.post<{ url: string }>('/items/images', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}
