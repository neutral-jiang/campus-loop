<template>
  <div class="order-list">
    <div class="page-head">
      <div>
        <h2>{{ isMerchant ? '订单管理' : '我的订单' }}</h2>
        <p>{{ isMerchant ? '查看卖出订单并审核买家下单' : '查看买入订单、取消待确认订单并确认线下完成' }}</p>
      </div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="filters">
      <el-select v-model="status" placeholder="全部状态" clearable style="width: 190px" @change="onFilter">
        <el-option v-for="(label, value) in ORDER_STATUS_LABEL" :key="value" :label="label" :value="value" />
      </el-select>
    </div>

    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="errorMsg" type="error" :description="errorMsg" />
    <el-empty v-else-if="!orders.length" description="暂无订单" />
    <template v-else>
      <el-table :data="orders" border>
        <el-table-column label="订单号" width="240">
          <template #default="{ row }: { row: OrderVO }">
            <el-button link type="primary" @click="router.push(`/orders/${row.id}`)">{{ row.orderNo }}</el-button>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="240">
          <template #default="{ row }: { row: OrderVO }">
            <div class="item-cell">
              <el-image v-if="row.itemImageUrl" :src="row.itemImageUrl" fit="cover" class="item-cover" />
              <div>
                <div class="item-title">{{ row.itemTitle || `商品 ${row.itemId}` }}</div>
                <div class="item-meta">
                  <span v-if="row.categoryName">{{ row.categoryName }}</span>
                  <span>¥{{ row.price }}</span>
                </div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column :label="isMerchant ? '买家' : '商家'" min-width="140">
          <template #default="{ row }: { row: OrderVO }">
            <el-button
              v-if="!isMerchant"
              text
              type="primary"
              @click="router.push(`/sellers/${row.sellerId}`)"
            >{{ row.sellerNickname || `商家 ${row.sellerId}` }}</el-button>
            <span v-else>{{ row.buyerNickname || `买家 ${row.buyerId}` }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="150">
          <template #default="{ row }: { row: OrderVO }">
            <el-tag :type="ORDER_STATUS_TAG[row.status]">{{ ORDER_STATUS_LABEL[row.status] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170" />
        <el-table-column label="操作" min-width="240" fixed="right">
          <template #default="{ row }: { row: OrderVO }">
            <OrderActions :order="row" @updated="onUpdated" />
            <el-button size="small" link type="primary" @click="router.push(`/orders/${row.id}`)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="total > 0" class="pager">
        <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchOrders } from '@/api/order'
import { useAuthStore } from '@/stores/auth'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import OrderActions from '@/components/order/OrderActions.vue'
import {
  ORDER_STATUS_LABEL,
  ORDER_STATUS_TAG,
  type OrderStatus,
  type OrderVO,
} from '@/types/order'

const auth = useAuthStore()
const router = useRouter()
const isMerchant = computed(() => auth.role === 'MERCHANT')
const orders = ref<OrderVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const status = ref<OrderStatus | ''>('')
const loading = ref(false)
const errorMsg = ref('')

async function load() {
  loading.value = true
  errorMsg.value = ''
  try {
    const result = await fetchOrders({
      status: status.value || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    orders.value = result.items
    total.value = result.total
  } catch (e: any) {
    orders.value = []
    total.value = 0
    errorMsg.value = e?.response?.data?.message || '订单加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function onFilter() {
  page.value = 1
  load()
}

function onPageChange(change: { page: number; pageSize: number }) {
  page.value = change.page
  pageSize.value = change.pageSize
  load()
}

function onUpdated() {
  load()
}

onMounted(load)
</script>

<style scoped>
.order-list { max-width: 1320px; margin: 0 auto; }
.page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-head h2 { margin: 0 0 6px; }
.page-head p { margin: 0; color: #909399; font-size: 13px; }
.filters { display: flex; gap: 12px; margin-bottom: 16px; }
.item-cell { display: flex; align-items: center; gap: 10px; }
.item-cover { width: 48px; height: 48px; border-radius: 6px; flex-shrink: 0; background: #f5f7fa; }
.item-title { color: #303133; line-height: 1.4; }
.item-meta { display: flex; gap: 8px; color: #909399; font-size: 12px; margin-top: 4px; }
.pager { display: flex; justify-content: center; margin-top: 16px; }
</style>
