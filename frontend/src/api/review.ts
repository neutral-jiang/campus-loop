// =============================================================================
// B 域评价与信誉接口层（Issue #7）
// 公开接口（游客可访问）：商品/商家评价列表、商家信誉汇总
// 登录接口：买家对本人已完成订单提交评价
// 后端 Controller 路径前缀 /api/v1，由 http 实例 baseURL 提供。
// =============================================================================
import http from './http'
import type {
  PageResult,
  ReputationVO,
  ReviewableOrderVO,
  ReviewSubmitPayload,
  ReviewVO,
} from '@/types/review'

/** 买家：提交本人已完成订单评价（一单一评，重复 409） */
export function submitReview(payload: ReviewSubmitPayload) {
  return http.post<ReviewVO>('/reviews', payload)
}

/** 买家：本人已完成订单及评价状态，供评价入口展示 */
export function fetchReviewableOrders() {
  return http.get<ReviewableOrderVO[]>('/reviews/reviewable-orders')
}

/** 公开：按商品分页列出评价（最新在前） */
export function fetchItemReviews(itemId: string, params: { page: number; pageSize: number }) {
  return http.get<PageResult<ReviewVO>>(`/items/${itemId}/reviews`, { params })
}

/** 公开：按商家分页列出评价（最新在前） */
export function fetchSellerReviews(sellerId: string, params: { page: number; pageSize: number }) {
  return http.get<PageResult<ReviewVO>>(`/merchants/${sellerId}/reviews`, { params })
}

/** 公开：商家信誉汇总（平均分 1 位小数 + 评价数；无评价平均分 null） */
export function fetchSellerReputation(sellerId: string) {
  return http.get<ReputationVO>(`/merchants/${sellerId}/reputation`)
}
