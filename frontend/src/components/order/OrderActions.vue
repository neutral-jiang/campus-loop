<template>
  <div class="order-actions">
    <el-button
      v-if="isBuyer && order.status === 'PENDING_CONFIRM'"
      size="small"
      :loading="busy"
      @click="onCancel"
    >取消订单</el-button>
    <el-button
      v-if="isBuyer && order.status === 'CONFIRMED'"
      size="small"
      type="primary"
      :loading="busy"
      @click="onComplete"
    >确认完成</el-button>
    <el-button
      v-if="isBuyer && order.status === 'COMPLETED'"
      size="small"
      type="primary"
      @click="goReview"
    >去评价</el-button>
    <el-button
      v-if="isSeller && order.status === 'PENDING_CONFIRM'"
      size="small"
      type="primary"
      :loading="busy"
      @click="onConfirm"
    >确认订单</el-button>
    <el-button
      v-if="isSeller && order.status === 'PENDING_CONFIRM'"
      size="small"
      type="danger"
      plain
      :loading="busy"
      @click="onReject"
    >拒绝</el-button>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelOrder, completeOrder, confirmOrder, rejectOrder } from '@/api/order'
import type { OrderVO } from '@/types/order'
import { useAuthStore } from '@/stores/auth'

const props = defineProps<{ order: OrderVO }>()
const emit = defineEmits<{ (event: 'updated', order: OrderVO): void }>()
const auth = useAuthStore()
const router = useRouter()
const busy = ref(false)

const isBuyer = computed(() => auth.role === 'USER')
const isSeller = computed(() => auth.role === 'MERCHANT')

async function run(action: () => Promise<OrderVO>, successMessage: string) {
  if (busy.value) return
  busy.value = true
  try {
    const updated = await action()
    ElMessage.success(successMessage)
    emit('updated', updated)
  } catch {
    // 请求拦截器已统一展示后端错误；这里仅避免未处理 Promise。
  } finally {
    busy.value = false
  }
}

async function onConfirm() {
  try {
    await ElMessageBox.confirm('确认接受这笔订单吗？', '确认订单', { type: 'warning' })
  } catch {
    return
  }
  await run(() => confirmOrder(props.order.id), '订单已确认')
}

async function onReject() {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('拒绝原因（可选，最多 255 字）', '拒绝订单', {
      inputPlaceholder: '例如：商品已经售出',
      inputValidator: (value: string) => !value || value.length <= 255 || '拒绝原因不能超过 255 字',
      confirmButtonText: '拒绝订单',
      cancelButtonText: '取消',
    })
    reason = result.value || ''
  } catch {
    return
  }
  await run(() => rejectOrder(props.order.id, reason), '订单已拒绝')
}

async function onCancel() {
  try {
    await ElMessageBox.confirm('取消后商品会恢复在售，确定取消这笔订单吗？', '取消订单', {
      type: 'warning',
    })
  } catch {
    return
  }
  await run(() => cancelOrder(props.order.id), '订单已取消')
}

async function onComplete() {
  try {
    await ElMessageBox.confirm('请确认已经完成线下交易并收到商品。', '确认完成订单', {
      type: 'warning',
    })
  } catch {
    return
  }
  await run(() => completeOrder(props.order.id), '订单已完成')
}

function goReview() {
  router.push('/my/reviews')
}
</script>

<style scoped>
.order-actions { display: flex; gap: 8px; flex-wrap: wrap; }
</style>
