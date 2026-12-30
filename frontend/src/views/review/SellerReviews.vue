<template>
  <div class="seller-reviews">
    <div class="page-head">
      <div>
        <h2>商家信誉与评价</h2>
        <p>商家 ID：{{ sellerId }}</p>
      </div>
      <el-button @click="router.back()">返回</el-button>
    </div>
    <SellerReputationSummary :seller-id="sellerId" :show-detail="false" />
    <el-card class="reviews-card" shadow="never">
      <template #header>全部评价</template>
      <ReviewList :seller-id="sellerId" />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ReviewList from '@/components/review/ReviewList.vue'
import SellerReputationSummary from '@/components/review/SellerReputationSummary.vue'

const route = useRoute()
const router = useRouter()
const sellerId = computed(() => String(route.params.sellerId || ''))
</script>

<style scoped>
.seller-reviews { max-width: 900px; margin: 0 auto; }
.page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-head h2 { margin: 0 0 6px; }
.page-head p { margin: 0; color: #909399; }
.reviews-card { margin-top: 20px; }
</style>
