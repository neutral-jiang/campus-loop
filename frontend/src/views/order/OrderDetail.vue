<template>
  <div class="order-detail">
    <div class="page-head">
      <el-button @click="router.back()">返回</el-button>
      <h2>订单详情</h2>
    </div>

    <StateBlock v-if="state === 'loading'" type="loading" />
    <StateBlock v-else-if="state === '404'" type="404" description="订单不存在或无权查看" />
    <StateBlock v-else-if="state === 'error'" type="error" :description="errorMsg" />

    <el-card v-else-if="order" shadow="never">
      <template #header>
        <div class="order-head">
          <div>
            <span class="order-no">{{ order.orderNo }}</span>
            <el-tag :type="ORDER_STATUS_TAG[order.status]" class="status-tag">
              {{ ORDER_STATUS_LABEL[order.status] }}
            </el-tag>
          </div>
          <OrderActions :order="order" @updated="onUpdated" />
        </div>
      </template>

      <div class="item-row">
        <el-image v-if="order.itemImageUrl" :src="order.itemImageUrl" fit="cover" class="item-cover" />
        <div>
          <div class="item-title">{{ order.itemTitle || `商品 ${order.itemId}` }}</div>
          <div class="item-meta">
            <span v-if="order.categoryName">{{ order.categoryName }}</span>
            <span class="price">¥{{ order.price }}</span>
          </div>
        </div>
      </div>

      <el-descriptions :column="2" border class="detail-table">
        <el-descriptions-item label="买家">{{ order.buyerNickname || `买家 ${order.buyerId}` }}</el-descriptions-item>
        <el-descriptions-item label="商家">
          <el-button v-if="order.sellerNickname" text type="primary" @click="router.push(`/sellers/${order.sellerId}`)">
            {{ order.sellerNickname }}
          </el-button>
          <span v-else>商家 {{ order.sellerId }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ order.createdAt }}</el-descriptions-item>
        <el-descriptions-item label="确认时间">{{ order.confirmedAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="完成时间">{{ order.completedAt || '—' }}</el-descriptions-item>
        <el-descriptions-item label="取消时间">{{ order.cancelledAt || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="order.rejectReason" label="拒绝原因" :span="2">
          {{ order.rejectReason }}
        </el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchOrder } from '@/api/order'
import StateBlock from '@/components/common/StateBlock.vue'
import OrderActions from '@/components/order/OrderActions.vue'
import {
  ORDER_STATUS_LABEL,
  ORDER_STATUS_TAG,
  type OrderVO,
} from '@/types/order'

const route = useRoute()
const router = useRouter()
const order = ref<OrderVO | null>(null)
const state = ref<'loading' | '404' | 'error' | 'done'>('loading')
const errorMsg = ref('')

async function load() {
  state.value = 'loading'
  try {
    order.value = await fetchOrder(String(route.params.id))
    state.value = 'done'
  } catch (e: any) {
    if (e?.response?.status === 404) state.value = '404'
    else {
      state.value = 'error'
      errorMsg.value = e?.response?.data?.message || '订单加载失败'
    }
  }
}

function onUpdated(updated: OrderVO) {
  order.value = updated
}

onMounted(load)
</script>

<style scoped>
.order-detail { max-width: 960px; margin: 0 auto; }
.page-head { display: flex; align-items: center; gap: 16px; margin-bottom: 16px; }
.page-head h2 { margin: 0; }
.order-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.order-no { font-weight: 600; margin-right: 10px; }
.item-row { display: flex; align-items: center; gap: 14px; margin-bottom: 20px; }
.item-cover { width: 84px; height: 84px; border-radius: 8px; background: #f5f7fa; flex-shrink: 0; }
.item-title { font-size: 16px; font-weight: 600; }
.item-meta { display: flex; gap: 12px; margin-top: 8px; color: #909399; }
.price { color: #e64545; font-weight: 600; }
.detail-table { margin-top: 8px; }
</style>
