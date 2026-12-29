// =============================================================================
// B 域评价与信誉接口层（Issue #7）
// 公开接口（游客可访问）：商品/商家评价列表、商家信誉汇总
// 登录接口：买家对本人已完成订单提交评价
// 后端 Controller 路径前缀 /api/v1，由 http 实例 baseURL 提供。
// =============================================================================
import http from './http'
import type {
  PageResult,
  RatingSummary,
  ReviewSubmitPayload,
  ReviewVO,
} from '@/types/review'

/** 买家：提交本人已完成订单评价（一单一评，重复 409） */
export function submitReview(payload: ReviewSubmitPayload) {
  return http.post<ReviewVO>('/reviews', payload)
}

/** 公开：按商品分页列出评价（最新在前） */
export function fetchItemReviews(itemId: string, params: { page: number; pageSize: number }) {
  return http.get<PageResult<ReviewVO>>(`/reviews/items/${itemId}`, { params })
}

/** 公开：按商家分页列出评价（最新在前） */
export function fetchSellerReviews(sellerId: string, params: { page: number; pageSize: number }) {
  return http.get<PageResult<ReviewVO>>(`/reviews/sellers/${sellerId}`, { params })
}

/** 公开：商家信誉汇总（平均分 1 位小数 + 评价数；无评价平均分 null） */
export function fetchSellerSummary(sellerId: string) {
  return http.get<RatingSummary>(`/reviews/sellers/${sellerId}/summary`)
}
