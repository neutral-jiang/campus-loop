export type OrderStatus =
  | 'PENDING_CONFIRM'
  | 'CONFIRMED'
  | 'COMPLETED'
  | 'REJECTED'
  | 'CANCELLED'

export interface OrderVO {
  id: string
  orderNo: string
  itemId: string
  itemTitle: string | null
  itemImageUrl: string | null
  categoryId: string | null
  categoryName: string | null
  price: string
  buyerId: string
  buyerNickname: string | null
  sellerId: string
  sellerNickname: string | null
  status: OrderStatus
  buyerRemark: string | null
  rejectReason: string | null
  createdAt: string
  confirmedAt: string | null
  completedAt: string | null
  cancelledAt: string | null
}

export interface OrderCreatePayload {
  itemId: string | number
}

export const ORDER_STATUS_LABEL: Record<OrderStatus, string> = {
  PENDING_CONFIRM: '待商家确认',
  CONFIRMED: '已确认，待线下完成',
  COMPLETED: '已完成',
  REJECTED: '已拒绝',
  CANCELLED: '已取消',
}

export const ORDER_STATUS_TAG: Record<OrderStatus, 'primary' | 'success' | 'warning' | 'info' | 'danger'> = {
  PENDING_CONFIRM: 'warning',
  CONFIRMED: 'primary',
  COMPLETED: 'success',
  REJECTED: 'danger',
  CANCELLED: 'info',
}
