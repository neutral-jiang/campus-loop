<template>
  <div class="membership-page">
    <div class="page-head">
      <div>
        <h2>会员中心</h2>
        <p class="page-desc">购买月度会员，延长发布商品、发起交易等所需的会员资格。</p>
      </div>
      <el-tag type="warning" effect="plain" size="large">模拟支付</el-tag>
    </div>

    <el-alert
      title="本页面为课程演示的模拟支付，不会跳转真实支付渠道，也不会产生真实扣款。"
      type="warning"
      :closable="false"
      show-icon
      class="mock-alert"
    />

    <el-alert
      v-if="actionMessage"
      :title="actionMessage"
      :type="actionMessageType"
      show-icon
      class="action-alert"
      @close="actionMessage = ''"
    />

    <el-card shadow="never" class="status-card">
      <template #header>
        <div class="card-head">
          <span>当前会员资格</span>
          <el-button type="primary" link :loading="refreshing" @click="refreshStatus">刷新状态</el-button>
        </div>
      </template>
      <StateBlock v-if="loadingStatus" type="loading" />
      <template v-else-if="statusError">
        <StateBlock type="error" description="会员状态加载失败，请稍后重试" />
        <div class="center"><el-button @click="loadStatus">重新加载</el-button></div>
      </template>
      <div v-else class="status-body">
        <div class="status-main">
          <el-tag :type="status?.active ? 'success' : 'info'" size="large">
            {{ status?.active ? '有效会员' : status?.validUntil ? '已过期' : '未开通' }}
          </el-tag>
          <p v-if="status?.active" class="status-line">
            当前方案：{{ status.planName || '月度会员' }}，有效期至 <strong>{{ status.validUntil }}</strong>
          </p>
          <p v-else-if="status?.validUntil" class="status-line">
            上次有效期至 {{ status.validUntil }}，续费后可重新获得会员资格。
          </p>
          <p v-else class="status-line">当前账号还不是会员，购买月度会员后可获得 30 天会员有效期。</p>
        </div>
        <p class="status-tip">会员资格由已支付会员订单的有效期推导；管理员账号不参与会员购买。</p>
      </div>
    </el-card>

    <el-card shadow="never" class="plan-card">
      <template #header>
        <div class="card-head">
          <span>购买会员</span>
          <el-tag type="warning" effect="plain">模拟支付</el-tag>
        </div>
      </template>
      <StateBlock v-if="loadingPlans" type="loading" />
      <template v-else-if="plansError">
        <StateBlock type="error" description="会员方案加载失败，请稍后重试" />
        <div class="center"><el-button @click="loadPlans">重新加载</el-button></div>
      </template>
      <el-empty v-else-if="!plans.length" description="暂无可购买的会员方案" />
      <template v-else>
        <div class="plan-grid">
          <div
            v-for="plan in plans"
            :key="plan.planCode"
            class="plan-item"
            :class="{ selected: selectedPlanCode === plan.planCode }"
            @click="selectedPlanCode = plan.planCode"
          >
            <div class="plan-title">
              {{ plan.planName }}
              <el-tag v-if="status?.active && status.planCode === plan.planCode" size="small" type="success">当前生效</el-tag>
            </div>
            <div class="plan-price">
              <span class="currency">¥</span>{{ plan.amount }}
              <span class="period">/ {{ plan.durationDays }} 天</span>
            </div>
            <p class="plan-desc">模拟支付成功后，从当前有效期与当前时间中较晚者起延长 {{ plan.durationDays }} 天。</p>
            <el-radio v-model="selectedPlanCode" :value="plan.planCode" @click.stop>选择该方案</el-radio>
          </div>
        </div>
        <div class="purchase-actions">
          <el-button type="primary" :loading="creating" :disabled="!selectedPlanCode" @click="onCreateOrder">
            创建会员订单
          </el-button>
          <span class="hint">金额与时长由后端按套餐计算，不接收客户端填写的金额。</span>
        </div>
      </template>
    </el-card>

    <el-card shadow="never" class="orders-card">
      <template #header>
        <div class="card-head">
          <span>我的会员订单</span>
          <div class="order-tools">
            <el-select v-model="orderStatusFilter" placeholder="全部状态" clearable style="width: 130px" @change="onFilterChange">
              <el-option label="待支付" value="PENDING" />
              <el-option label="已支付" value="PAID" />
              <el-option label="支付失败" value="FAILED" />
              <el-option label="已取消" value="CANCELLED" />
            </el-select>
            <el-button :loading="loadingOrders" @click="loadOrders">刷新订单</el-button>
          </div>
        </div>
      </template>
      <StateBlock v-if="loadingOrders && !orders.length" type="loading" />
      <template v-else-if="ordersError">
        <StateBlock type="error" description="会员订单加载失败，请稍后重试" />
        <div class="center"><el-button @click="loadOrders">重新加载</el-button></div>
      </template>
      <el-empty v-else-if="!orders.length" description="暂无会员订单，先创建一个模拟支付订单吧" />
      <template v-else>
        <el-table :data="orders" stripe>
          <el-table-column prop="orderNo" label="订单号" min-width="190" />
          <el-table-column label="方案" min-width="130">
            <template #default="{ row }">{{ row.planName }}（{{ row.durationDays }} 天）</template>
          </el-table-column>
          <el-table-column label="金额" width="90">
            <template #default="{ row }">¥{{ row.amount }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="orderTagType(row.status)">{{ orderStatusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="创建时间" min-width="170" />
          <el-table-column label="会员有效期" min-width="190">
            <template #default="{ row }">
              <span v-if="row.validFrom">{{ row.validFrom }}<br />至 {{ row.validUntil }}</span>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" min-width="230" fixed="right">
            <template #default="{ row }">
              <div v-if="row.status === 'PENDING'" class="order-actions">
                <el-button size="small" type="primary" :loading="actionOrderId === row.id" @click="onPay(row, 'SUCCESS')">
                  模拟支付成功
                </el-button>
                <el-button size="small" :loading="actionOrderId === row.id" @click="onPay(row, 'FAILED')">
                  模拟失败
                </el-button>
                <el-button size="small" type="danger" plain :loading="actionOrderId === row.id" @click="onCancel(row)">
                  取消
                </el-button>
              </div>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
        <CommonPagination
          v-if="ordersTotal > 0"
          :page="ordersPage"
          :page-size="ordersPageSize"
          :total="ordersTotal"
          @change="onPageChange"
        />
      </template>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import {
  cancelMembershipOrder,
  createMembershipOrder,
  getMyMembership,
  getPlans,
  listMembershipOrders,
  payMembershipOrder,
  type MembershipOrder,
  type MembershipOrderStatus,
  type MembershipPlan,
  type MembershipStatus,
  type MockPaymentResult,
} from '@/api/membership'

const plans = ref<MembershipPlan[]>([])
const selectedPlanCode = ref('')
const status = ref<MembershipStatus | null>(null)
const orders = ref<MembershipOrder[]>([])
const ordersTotal = ref(0)
const ordersPage = ref(1)
const ordersPageSize = ref(10)
const orderStatusFilter = ref<MembershipOrderStatus | ''>('')

const loadingPlans = ref(false)
const loadingStatus = ref(false)
const loadingOrders = ref(false)
const refreshing = ref(false)
const creating = ref(false)
const plansError = ref(false)
const statusError = ref(false)
const ordersError = ref(false)
const actionOrderId = ref('')

const actionMessage = ref('')
const actionMessageType = ref<'success' | 'warning' | 'error'>('success')

function describeError(error: unknown, fallback: string): string {
  const candidate = error as { response?: { data?: { message?: string } }; message?: string }
  return candidate.response?.data?.message || candidate.message || fallback
}

async function loadPlans() {
  loadingPlans.value = true
  plansError.value = false
  try {
    plans.value = await getPlans()
    if (!selectedPlanCode.value && plans.value.length) {
      selectedPlanCode.value = plans.value[0].planCode
    }
  } catch {
    plansError.value = true
  } finally {
    loadingPlans.value = false
  }
}

async function loadStatus() {
  loadingStatus.value = true
  statusError.value = false
  try {
    status.value = await getMyMembership()
  } catch {
    statusError.value = true
  } finally {
    loadingStatus.value = false
  }
}

async function loadOrders() {
  loadingOrders.value = true
  ordersError.value = false
  try {
    const page = await listMembershipOrders({
      status: orderStatusFilter.value || undefined,
      page: ordersPage.value,
      pageSize: ordersPageSize.value,
    })
    orders.value = page.items
    ordersTotal.value = page.total
  } catch {
    ordersError.value = true
  } finally {
    loadingOrders.value = false
  }
}

async function refreshStatus() {
  refreshing.value = true
  await Promise.all([loadStatus(), loadOrders()])
  refreshing.value = false
}

async function onCreateOrder() {
  if (!selectedPlanCode.value) return
  creating.value = true
  actionMessage.value = ''
  try {
    await createMembershipOrder(selectedPlanCode.value)
    orderStatusFilter.value = 'PENDING'
    ordersPage.value = 1
    await Promise.all([loadOrders(), loadStatus()])
    actionMessageType.value = 'success'
    actionMessage.value = '会员订单已创建，请在下方订单中点击“模拟支付成功”或“模拟失败”完成演示。'
  } catch (error) {
    actionMessageType.value = 'error'
    actionMessage.value = describeError(error, '创建会员订单失败，请稍后重试')
  } finally {
    creating.value = false
  }
}

async function onPay(order: MembershipOrder, result: MockPaymentResult) {
  actionOrderId.value = order.id
  actionMessage.value = ''
  try {
    await payMembershipOrder(order.id, result)
    // 支付后回到全部订单，确保状态已变化的订单仍然可见
    orderStatusFilter.value = ''
    ordersPage.value = 1
    await Promise.all([loadStatus(), loadOrders()])
    actionMessageType.value = result === 'FAILED' ? 'warning' : 'success'
    actionMessage.value =
      result === 'FAILED'
        ? '模拟支付失败，订单已关闭；可重新创建订单。'
        : '模拟支付成功，会员有效期已更新。'
  } catch (error) {
    actionMessageType.value = 'error'
    actionMessage.value = describeError(error, '模拟支付失败，请稍后重试')
  } finally {
    actionOrderId.value = ''
  }
}

async function onCancel(order: MembershipOrder) {
  actionOrderId.value = order.id
  actionMessage.value = ''
  try {
    await cancelMembershipOrder(order.id)
    orderStatusFilter.value = ''
    ordersPage.value = 1
    await loadOrders()
    actionMessageType.value = 'warning'
    actionMessage.value = '会员订单已取消。'
  } catch (error) {
    actionMessageType.value = 'error'
    actionMessage.value = describeError(error, '取消会员订单失败，请稍后重试')
  } finally {
    actionOrderId.value = ''
  }
}

function onPageChange(payload: { page: number; pageSize: number }) {
  ordersPage.value = payload.page
  ordersPageSize.value = payload.pageSize
  void loadOrders()
}

function onFilterChange() {
  ordersPage.value = 1
  void loadOrders()
}

const orderStatusLabels: Record<MembershipOrderStatus, string> = {
  PENDING: '待支付',
  PAID: '已支付',
  FAILED: '支付失败',
  CANCELLED: '已取消',
}

const orderStatusTagTypes: Record<MembershipOrderStatus, 'success' | 'warning' | 'danger' | 'info'> = {
  PENDING: 'warning',
  PAID: 'success',
  FAILED: 'danger',
  CANCELLED: 'info',
}

function orderStatusText(value: MembershipOrderStatus) {
  return orderStatusLabels[value] ?? value
}

function orderTagType(value: MembershipOrderStatus) {
  return orderStatusTagTypes[value] ?? 'info'
}

onMounted(() => {
  void Promise.all([loadPlans(), loadStatus(), loadOrders()])
})
</script>

<style scoped>
.membership-page { display: flex; flex-direction: column; gap: 16px; padding-bottom: 24px; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-head h2 { margin: 0; }
.page-desc { margin: 6px 0 0; color: #909399; font-size: 13px; }
.mock-alert { margin-bottom: 2px; }
.action-alert { margin-bottom: 2px; }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.status-body { display: flex; flex-direction: column; gap: 8px; }
.status-main { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.status-line { margin: 0; color: #606266; }
.status-tip { margin: 0; color: #909399; font-size: 12px; }
.plan-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 16px; }
.plan-item { border: 1px solid #dcdfe6; border-radius: 8px; padding: 16px; cursor: pointer; }
.plan-item.selected { border-color: #409eff; box-shadow: 0 0 0 1px #409eff; }
.plan-title { display: flex; align-items: center; gap: 8px; font-size: 16px; font-weight: 600; }
.plan-price { margin: 12px 0 4px; font-size: 28px; font-weight: 700; color: #e64340; }
.currency { font-size: 16px; margin-right: 2px; }
.period { font-size: 13px; color: #606266; font-weight: 400; }
.plan-desc { margin: 8px 0 12px; color: #909399; font-size: 12px; line-height: 1.6; }
.purchase-actions { display: flex; align-items: center; gap: 12px; margin-top: 16px; flex-wrap: wrap; }
.hint { color: #909399; font-size: 12px; }
.order-tools { display: flex; align-items: center; gap: 8px; }
.order-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.order-actions .el-button + .el-button { margin-left: 0; }
.muted { color: #909399; }
.center { display: flex; justify-content: center; margin-top: -8px; }
</style>
