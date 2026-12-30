<template>
  <div class="review-list" v-loading="loading">
    <el-alert v-if="errorMsg" :title="errorMsg" type="error" :closable="false" />
    <el-empty v-else-if="!reviews.length" description="暂无评价" :image-size="72" />
    <div v-else class="review-items">
      <article v-for="review in reviews" :key="review.id" class="review-item">
        <div class="review-head">
          <el-rate :model-value="review.rating" disabled />
          <span class="review-user">{{ review.buyerNickname || '匿名买家' }}</span>
          <time>{{ formatTime(review.createdAt) }}</time>
        </div>
        <p class="review-content">{{ review.content || '该买家未填写文字评价' }}</p>
      </article>
    </div>
    <div v-if="total > pageSize" class="pager">
      <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { fetchItemReviews, fetchSellerReviews } from '@/api/review'
import CommonPagination from '@/components/common/CommonPagination.vue'
import type { ReviewVO } from '@/types/review'

const props = defineProps<{ itemId?: string; sellerId?: string }>()
const reviews = ref<ReviewVO[]>([])
const loading = ref(false)
const errorMsg = ref('')
const page = ref(1)
const pageSize = ref(5)
const total = ref(0)

async function load() {
  if (!props.itemId && !props.sellerId) return
  loading.value = true
  errorMsg.value = ''
  try {
    const params = { page: page.value, pageSize: pageSize.value }
    const result = props.itemId
      ? await fetchItemReviews(props.itemId, params)
      : await fetchSellerReviews(props.sellerId!, params)
    reviews.value = result.items
    total.value = result.total
  } catch (e: any) {
    reviews.value = []
    total.value = 0
    errorMsg.value = e?.response?.data?.message || '评价加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function onPageChange(change: { page: number; pageSize: number }) {
  page.value = change.page
  pageSize.value = change.pageSize
  load()
}

function formatTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN')
}

watch(() => [props.itemId, props.sellerId], () => {
  page.value = 1
  load()
})
onMounted(load)
</script>

<style scoped>
.review-list { min-height: 100px; }
.review-item { padding: 16px 0; border-bottom: 1px solid #ebeef5; }
.review-item:last-child { border-bottom: 0; }
.review-head { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.review-user { color: #606266; font-size: 13px; }
.review-head time { margin-left: auto; color: #909399; font-size: 12px; }
.review-content { margin: 10px 0 0; color: #303133; line-height: 1.7; white-space: pre-wrap; }
.pager { display: flex; justify-content: center; margin-top: 16px; }
</style>
