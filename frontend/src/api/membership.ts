import http from './http'

export type MembershipOrderStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED'
export type MockPaymentResult = 'SUCCESS' | 'FAILED'

export interface MembershipPlan {
  planCode: string
  planName: string
  amount: string
  durationDays: number
}

export interface MembershipStatus {
  active: boolean
  validUntil: string | null
  planCode: string | null
  planName: string | null
}

export interface MembershipOrder {
  id: string
  orderNo: string
  userId: string
  planCode: string
  planName: string
  amount: string
  durationDays: number
  status: MembershipOrderStatus
  validFrom: string | null
  validUntil: string | null
  paidAt: string | null
  createdAt: string | null
  updatedAt: string | null
}

export interface MembershipOrderPage {
  items: MembershipOrder[]
  total: number
  page: number
  pageSize: number
}

export interface MembershipOrderQuery {
  status?: MembershipOrderStatus | ''
  page: number
  pageSize: number
}

export function getPlans(): Promise<MembershipPlan[]> {
  return http.get('/membership/plans') as unknown as Promise<MembershipPlan[]>
}

export function getMyMembership(): Promise<MembershipStatus> {
  return http.get('/membership/me') as unknown as Promise<MembershipStatus>
}

export function createMembershipOrder(planCode: string): Promise<MembershipOrder> {
  return http.post('/membership/orders', { planCode }) as unknown as Promise<MembershipOrder>
}

export function listMembershipOrders(params: MembershipOrderQuery): Promise<MembershipOrderPage> {
  return http.get('/membership/orders', { params }) as unknown as Promise<MembershipOrderPage>
}

export function payMembershipOrder(orderId: string, result: MockPaymentResult): Promise<MembershipOrder> {
  return http.post(`/membership/orders/${orderId}/pay`, { result }) as unknown as Promise<MembershipOrder>
}

export function cancelMembershipOrder(orderId: string): Promise<MembershipOrder> {
  return http.post(`/membership/orders/${orderId}/cancel`) as unknown as Promise<MembershipOrder>
}
