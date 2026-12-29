// =============================================================================
// B 域商品类型定义（Issue #6，BR-03）
// 与后端真实 schema（item / item_image / item_category）和统一响应/分页对齐。
// ID 用字符串、金额两位小数字符串；字段名与后端 VO（lowerCamelCase）一致。
// =============================================================================

/** 商品状态枚举 */
export type ItemStatus = 'ON_SALE' | 'LOCKED' | 'SOLD' | 'OFF_SHELF'

/** 商品状态中文映射 */
export const ITEM_STATUS_LABEL: Record<ItemStatus, string> = {
  ON_SALE: '在售',
  LOCKED: '已锁定',
  SOLD: '已售出',
  OFF_SHELF: '已下架',
}

/** 成色等级 */
export type ConditionLevel = 'NEW' | 'LIKE_NEW' | 'GOOD' | 'FAIR'

export const CONDITION_LABEL: Record<ConditionLevel, string> = {
  NEW: '全新',
  LIKE_NEW: '几乎全新',
  GOOD: '良好',
  FAIR: '轻微使用',
}

/** 商品分类 */
export interface Category {
  id: string
  name: string
  icon?: string | null
  sortOrder: number
}

/** 商品图片 */
export interface ItemImage {
  id: string
  url: string
  sortOrder: number
}

/** 商品详情 VO（与后端 ItemView 对齐） */
export interface ItemVO {
  id: string
  sellerId: string
  categoryId: number | null
  categoryName: string
  title: string
  summary: string | null
  descriptionHtml: string
  /** 金额，两位小数字符串，如 "99.00" */
  price: string
  conditionLevel: ConditionLevel
  status: ItemStatus
  viewCount: number
  createdAt: string
  images: ItemImage[]
}

/** 分页结构（与约定 5.2 一致） */
export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  pageSize: number
}

/** 公开列表/搜索查询参数 */
export interface ItemQuery {
  /** 关键词：标题 + 描述文本 */
  keyword?: string
  categoryId?: number | ''
  minPrice?: string
  maxPrice?: string
  page: number
  pageSize: number
}

/** 发布/编辑商品请求体（与后端 ItemUpsertRequest 对齐） */
export interface ItemUpsertPayload {
  categoryId: number | string
  title: string
  summary?: string
  description: string
  /** 金额，两位小数字符串 */
  price: string
  conditionLevel?: string
  /** 图片相对 URL 列表，1-9 张，顺序即展示顺序 */
  imageUrls: string[]
}

/** 表单校验常量（BR-03） */
export const ITEM_RULES = {
  titleMin: 2,
  titleMax: 80,
  summaryMax: 300,
  priceMin: 0.01,
  priceMax: 99999.99,
  descriptionMax: 50000,
  imageMin: 1,
  imageMax: 9,
  imageMaxSizeMB: 5,
  imageTypes: ['image/jpeg', 'image/jpg', 'image/png', 'image/webp'],
} as const
