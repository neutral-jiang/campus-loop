// =============================================================================
// B 域评价与信誉类型定义（Issue #7，BR-05 / FR-B04 / FR-B05）
// 与后端 review 表、ReviewView / RatingSummary 对齐。ID 用字符串；字段名 lowerCamelCase。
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
  createdAt: string
}

/** 商家信誉汇总（与后端 RatingSummary 对齐）；无评价时 averageRating 为 null、reviewCount 为 0 */
export interface RatingSummary {
  /** 平均分，1 位小数字符串；无评价为 null */
  averageRating: string | null
  reviewCount: number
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
