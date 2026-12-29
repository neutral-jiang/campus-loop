<template>
  <div class="item-list">
    <!-- 筛选区占位：关键词、分类、价格区间，待 #6 接入 -->
    <el-card class="filter-bar" shadow="never">
      <el-form inline>
        <el-form-item label="关键词">
          <el-input v-model="keyword" placeholder="标题 / 描述" clearable />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="category" placeholder="全部分类" clearable style="width: 160px">
            <el-option label="图书教材" :value="1" />
            <el-option label="数码电子" :value="2" />
            <el-option label="服饰鞋包" :value="3" />
            <el-option label="生活用品" :value="4" />
            <el-option label="运动户外" :value="5" />
            <el-option label="其他" :value="6" />
          </el-select>
        </el-form-item>
        <el-form-item label="价格">
          <el-input-number v-model="minPrice" :min="0" placeholder="最低" />
          <span class="price-sep">—</span>
          <el-input-number v-model="maxPrice" :min="0" placeholder="最高" />
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 列表状态占位：loading / empty / error 由后续接口状态切换 -->
    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="error" type="error" description="商品加载失败，请稍后重试" />
    <StateBlock v-else-if="!items.length" type="empty" description="暂无在售商品" />

    <div v-else class="item-grid">
      <el-card v-for="item in items" :key="item.id" class="item-card" shadow="hover">
        <h4>{{ item.title }}</h4>
        <p class="price">¥{{ item.price }}</p>
      </el-card>
    </div>

    <CommonPagination
      v-if="total > 0"
      :page="page"
      :page-size="pageSize"
      :total="total"
      @change="onPageChange"
    />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'

const keyword = ref('')
const category = ref<number | undefined>(undefined)
const minPrice = ref<number | undefined>(undefined)
const maxPrice = ref<number | undefined>(undefined)

const loading = ref(false)
const error = ref(false)
const items = ref<Array<{ id: string; title: string; price: string }>>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  // 待 #6 接入接口后重新请求
}
</script>

<style scoped>
.filter-bar { margin-bottom: 16px; }
.price-sep { margin: 0 8px; }
.item-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}
.item-card h4 { margin: 0 0 8px; }
.price { color: #e64340; font-weight: 700; margin: 0; }
</style>
