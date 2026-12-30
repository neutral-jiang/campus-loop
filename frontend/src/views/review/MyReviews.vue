<template>
  <div class="my-reviews">
    <div class="page-head">
      <div>
        <h2>订单评价</h2>
        <p>仅展示本人已完成订单，每笔订单最多评价一次。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>
    <StateBlock v-if="loading" type="loading" />
    <template v-else-if="errorMsg">
      <StateBlock type="error" :description="errorMsg" />
      <div class="retry-row"><el-button type="primary" @click="load">重新加载</el-button></div>
    </template>
    <el-empty v-else-if="!orders.length" description="暂无可评价的已完成订单" />
    <el-table v-else :data="orders" border>
      <el-table-column prop="orderId" label="订单 ID" width="110" />
      <el-table-column label="商品" min-width="260">
        <template #default="{ row }">
          <div class="item-cell">
            <el-image v-if="row.coverUrl" :src="row.coverUrl" fit="cover" class="item-cover" />
            <div>
              <div class="item-title">{{ row.itemTitle || `商品 ${row.itemId}` }}</div>
              <div class="item-meta">
                <span v-if="row.categoryName">{{ row.categoryName }}</span>
                <span v-if="row.price">¥{{ row.price }}</span>
              </div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="商家" min-width="160">
        <template #default="{ row }">
          <el-button text type="primary" @click="router.push(`/sellers/${row.sellerId}`)">
            {{ row.sellerNickname || `商家 ${row.sellerId}` }}
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="评价状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="row.reviewed ? 'success' : 'warning'">
            {{ row.reviewed ? '已评价' : '待评价' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" align="center">
        <template #default="{ row }">
          <el-button
            v-if="!row.reviewed"
            type="primary"
            size="small"
            @click="router.push(`/orders/${row.orderId}/review`)"
          >
            去评价
          </el-button>
          <el-button
            v-else
            text
            type="primary"
            size="small"
            @click="router.push(`/sellers/${row.sellerId}`)"
          >
            查看评价
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchReviewableOrders } from '@/api/review'
import StateBlock from '@/components/common/StateBlock.vue'
import type { ReviewableOrderVO } from '@/types/review'

const router = useRouter()
const orders = ref<ReviewableOrderVO[]>([])
const loading = ref(false)
const errorMsg = ref('')

async function load() {
  loading.value = true
  errorMsg.value = ''
  try {
    orders.value = await fetchReviewableOrders()
  } catch (e: any) {
    errorMsg.value = e?.response?.data?.message || '可评价订单加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.my-reviews { max-width: 1080px; margin: 0 auto; }
.page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; }
.page-head h2 { margin: 0 0 6px; }
.page-head p { margin: 0; color: #909399; font-size: 13px; }
.item-cell { display: flex; align-items: center; gap: 10px; }
.item-cover { width: 48px; height: 48px; border-radius: 6px; flex-shrink: 0; background: #f5f7fa; }
.item-title { color: #303133; line-height: 1.4; }
.item-meta { display: flex; gap: 10px; color: #909399; font-size: 12px; margin-top: 4px; }
.retry-row { display: flex; justify-content: center; margin-top: -16px; }
</style>
