<template>
  <div class="item-detail">
    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="notFound" type="404" description="商品不存在或已下架" />
    <StateBlock v-else-if="forbidden" type="403" description="无权查看该商品" />
    <StateBlock v-else-if="error" type="error" description="商品加载失败，请稍后重试" />

    <template v-else>
      <el-card shadow="never">
        <h2>{{ item.title }}</h2>
        <p class="price">¥{{ item.price }}</p>
        <!-- 富文本描述与多图占位，待 #6 接入 -->
        <el-divider />
        <StateBlock type="empty" description="商品详情内容待接入" />
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import StateBlock from '@/components/common/StateBlock.vue'

const loading = ref(false)
const notFound = ref(false)
const forbidden = ref(false)
const error = ref(false)
const item = ref<{ title: string; price: string }>({ title: '', price: '0.00' })
</script>

<style scoped>
.price { color: #e64340; font-weight: 700; font-size: 20px; }
</style>
