<template>
  <div class="review-submit">
    <el-card v-if="!submitted" class="review-card">
      <template #header>
        <div>
          <h2>评价已完成订单</h2>
          <p>订单号：{{ orderId }}。评价提交后不可重复评价。</p>
        </div>
      </template>
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item label="评分（1–5 星）" required :error="ratingError">
          <el-rate v-model="rating" :max="5" show-score score-template="{value} 分" />
        </el-form-item>
        <el-form-item label="文字评价（选填，最多 500 字）" :error="contentError">
          <el-input
            v-model="content"
            type="textarea"
            :rows="6"
            maxlength="500"
            show-word-limit
            placeholder="分享商品状况、线下交易体验等"
          />
        </el-form-item>
        <el-alert v-if="submitError" :title="submitError" type="error" :closable="false" class="submit-error" />
        <div class="actions">
          <el-button @click="router.push('/my/reviews')">返回订单评价</el-button>
          <el-button type="primary" :loading="loading" @click="submit">提交评价</el-button>
        </div>
      </el-form>
    </el-card>
    <el-result v-else icon="success" title="评价提交成功" sub-title="商品评价和商家信誉已更新">
      <template #extra>
        <el-button @click="router.push('/my/reviews')">返回订单评价</el-button>
        <el-button type="primary" @click="router.push(`/sellers/${submitted.sellerId}`)">查看商家信誉</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { submitReview as postReview } from '@/api/review'
import { REVIEW_RULES, type ReviewVO } from '@/types/review'

const route = useRoute()
const router = useRouter()
const orderId = String(route.params.orderId || '')
const rating = ref(0)
const content = ref('')
const ratingError = ref('')
const contentError = ref('')
const submitError = ref('')
const loading = ref(false)
const submitted = ref<ReviewVO | null>(null)
const contentLength = computed(() => Array.from(content.value).length)

function validate() {
  ratingError.value = Number.isInteger(rating.value)
    && rating.value >= REVIEW_RULES.ratingMin
    && rating.value <= REVIEW_RULES.ratingMax
    ? ''
    : '请选择 1–5 星评分'
  contentError.value = contentLength.value <= REVIEW_RULES.contentMax ? '' : '文字评价不能超过 500 字'
  if (!/^\d+$/.test(orderId)) {
    submitError.value = '订单号不合法'
    return false
  }
  return !ratingError.value && !contentError.value
}

async function submit() {
  submitError.value = ''
  if (!validate()) {
    ElMessage.warning('请先检查评分和评价内容')
    return
  }
  loading.value = true
  try {
    submitted.value = await postReview({
      orderId,
      rating: rating.value,
      content: content.value.trim(),
    })
  } catch (e: any) {
    submitError.value = e?.response?.data?.message || '评价提交失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.review-submit { max-width: 720px; margin: 0 auto; }
.review-card h2 { margin: 0 0 6px; }
.review-card p { margin: 0; color: #909399; font-size: 13px; }
.submit-error { margin-bottom: 16px; }
.actions { display: flex; justify-content: flex-end; gap: 12px; }
</style>
