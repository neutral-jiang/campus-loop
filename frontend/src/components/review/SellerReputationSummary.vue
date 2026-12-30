<template>
  <el-card class="seller-summary" shadow="never" :loading="loading">
    <div v-if="errorMsg" class="summary-error">
      <el-alert :title="errorMsg" type="error" :closable="false" />
      <el-button text type="primary" @click="load">重新加载信誉</el-button>
    </div>
    <div v-else class="summary-row">
      <div>
        <div class="summary-label">商家信誉</div>
        <div class="summary-score">
          <strong>{{ summary?.averageRating ?? '暂无' }}</strong>
          <span v-if="summary?.averageRating">分</span>
        </div>
        <div class="summary-count">{{ summary?.reviewCount ?? 0 }} 条评价</div>
      </div>
      <el-rate
        v-if="summary?.averageRating"
        :model-value="Number(summary.averageRating)"
        disabled
        allow-half
      />
    </div>
    <el-button v-if="!errorMsg && showDetail" text type="primary" class="detail-link" @click="goDetail">
      查看商家全部评价
    </el-button>
  </el-card>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { fetchSellerReputation } from '@/api/review'
import type { ReputationVO } from '@/types/review'

const props = withDefaults(defineProps<{ sellerId: string; showDetail?: boolean }>(), {
  showDetail: true,
})
const router = useRouter()
const summary = ref<ReputationVO | null>(null)
const loading = ref(false)
const errorMsg = ref('')

async function load() {
  if (!props.sellerId) return
  loading.value = true
  errorMsg.value = ''
  try {
    summary.value = await fetchSellerReputation(props.sellerId)
  } catch (e: any) {
    summary.value = null
    errorMsg.value = e?.response?.data?.message || '商家信誉加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function goDetail() {
  router.push(`/sellers/${props.sellerId}`)
}

watch(() => props.sellerId, load)
onMounted(load)
</script>

<style scoped>
.seller-summary { margin-top: 18px; background: #fafafa; }
.summary-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.summary-label { color: #606266; font-size: 14px; }
.summary-score { margin-top: 4px; color: #e6a23c; }
.summary-score strong { font-size: 28px; }
.summary-score span { margin-left: 4px; }
.summary-count { color: #909399; font-size: 12px; margin-top: 3px; }
.detail-link { padding-left: 0; margin-top: 8px; }
.summary-error { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
</style>
