import http from './http'
import type { OrderCreatePayload, OrderStatus, OrderVO } from '@/types/order'
import type { PageResult } from '@/types/review'

export interface OrderQuery {
  status?: OrderStatus | ''
  page?: number
  pageSize?: number
}

/** 买家创建订单；需要有效会员，商品必须 ON_SALE。 */
export function createOrder(payload: OrderCreatePayload) {
  return http.post<OrderVO>('/orders', payload)
}

/** 买家查看买入订单，商家查看卖出订单。 */
export function fetchOrders(params: OrderQuery = {}) {
  return http.get<PageResult<OrderVO>>('/orders', { params })
}

/** 订单参与者查看详情；非参与方后端返回 404。 */
export function fetchOrder(orderId: string) {
  return http.get<OrderVO>(`/orders/${orderId}`)
}

export function confirmOrder(orderId: string) {
  return http.post<OrderVO>(`/orders/${orderId}/confirm`)
}

export function rejectOrder(orderId: string, rejectReason?: string) {
  return http.post<OrderVO>(`/orders/${orderId}/reject`, { rejectReason: rejectReason || null })
}

export function cancelOrder(orderId: string) {
  return http.post<OrderVO>(`/orders/${orderId}/cancel`)
}

export function completeOrder(orderId: string) {
  return http.post<OrderVO>(`/orders/${orderId}/complete`)
}
