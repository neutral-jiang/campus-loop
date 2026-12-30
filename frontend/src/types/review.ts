// =============================================================================
// B 域评价与信誉类型定义（Issue #7，BR-05 / FR-B04 / FR-B05）
// 与后端 review 表、ReviewView / ReputationView 对齐。ID 用字符串；字段名 lowerCamelCase。
// =============================================================================

/** 评价 VO（与后端 ReviewView 对齐） */
export interface ReviewVO {
  id: string
  orderId: string
  itemId: string
  reviewerId: string
  sellerId: string
  /** 1-5 星 */
  rating: number
  content: string | null
  /** 公开视图由 A 域 UserQueryService 补全；缺少账号时为 null */
  buyerNickname: string | null
  createdAt: string
}

/** 商家信誉汇总（契约 ReputationVO）；无评价时 averageRating 为 null、reviewCount 为 0 */
export interface ReputationVO {
  sellerId: string
  /** 平均分，1 位小数字符串；无评价为 null */
  averageRating: string | null
  reviewCount: number
}

/** 本人已完成订单及评价状态，供订单评价入口展示 */
export interface ReviewableOrderVO {
  orderId: string
  sellerId: string
  sellerNickname: string | null
  itemId: string
  itemTitle: string | null
  coverUrl: string | null
  price: string | null
  categoryName: string | null
  reviewed: boolean
  reviewId: string | null
}

/** 提交评价请求体（与后端 ReviewSubmitRequest 对齐） */
export interface ReviewSubmitPayload {
  orderId: number | string
  /** 1-5 整数 */
  rating: number
  /** 0-500 字，可空 */
  content?: string
}

/** 分页结构（与约定 5.2 一致） */
export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  pageSize: number
}

/** 表单校验常量（BR-05） */
export const REVIEW_RULES = {
  ratingMin: 1,
  ratingMax: 5,
  contentMax: 500,
} as const
