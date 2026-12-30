import http from './http'

export interface HotCategory {
  categoryId: string | null
  categoryName: string
  orderCount: number
  tradeAmount: string
}

export interface AnalyticsOverview {
  from: string
  to: string
  completedOrderCount: number
  completedTradeAmount: string
  membershipRevenue: string
  membershipOrderCount: number
  hotCategories: HotCategory[]
  carbonSavedKg: string
  carbonAssumption: string
  metricsAvailable: boolean
}

export interface AnalyticsQuery {
  from?: string
  to?: string
}

export function getAnalyticsOverview(params: AnalyticsQuery = {}): Promise<AnalyticsOverview> {
  return http.get('/admin/analytics/overview', { params }) as unknown as Promise<AnalyticsOverview>
}
