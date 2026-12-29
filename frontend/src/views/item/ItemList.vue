<template>
  <div class="item-list">
    <!-- 筛选区：关键词 / 分类 / 价格区间 -->
    <el-form :inline="true" :model="query" class="filter-bar" @submit.prevent>
      <el-form-item>
        <el-input
          v-model="query.keyword"
          placeholder="搜索标题或描述"
          clearable
          style="width: 200px"
          @keyup.enter="onSearch"
        />
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.categoryId" placeholder="全部分类" clearable style="width: 140px">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="Number(c.id)" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-input v-model="query.minPrice" placeholder="最低价" style="width: 100px" />
        <span class="price-sep">~</span>
        <el-input v-model="query.maxPrice" placeholder="最高价" style="width: 100px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="onSearch">搜索</el-button>
        <el-button @click="onReset">重置</el-button>
      </el-form-item>
    </el-form>

    <!-- 状态占位 -->
    <StateBlock v-if="state === 'loading'" type="loading" />
    <StateBlock v-else-if="state === 'error'" type="error" :description="errorMsg" />
    <StateBlock v-else-if="state === 'empty'" type="empty" description="暂无符合条件的商品" />

    <!-- 卡片网格 -->
    <div v-else class="card-grid">
      <el-card v-for="item in list" :key="item.id" class="item-card" shadow="hover" @click="goDetail(item.id)">
        <div class="card-cover">
          <img v-if="coverOf(item)" :src="coverOf(item)" :alt="item.title" />
          <el-image v-else-if="false" />
        </div>
        <div class="card-body">
          <div class="card-title">{{ item.title }}</div>
          <div class="card-price">¥{{ item.price }}</div>
          <div class="card-meta">{{ item.categoryName }} · {{ ITEM_STATUS_LABEL[item.status] }}</div>
        </div>
      </el-card>
    </div>

    <!-- 分页 -->
    <div v-if="total > 0" class="pager">
      <CommonPagination :page="query.page" :page-size="query.pageSize" :total="total" @change="onPageChange" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchItems, fetchCategories } from '@/api/item'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import { ITEM_STATUS_LABEL, type Category, type ItemQuery, type ItemVO } from '@/types/item'

const router = useRouter()

const categories = ref<Category[]>([])
const list = ref<ItemVO[]>([])
const total = ref(0)
const state = ref<'loading' | 'empty' | 'error' | 'done'>('loading')
const errorMsg = ref('')

const query = reactive<ItemQuery>({
  keyword: '',
  categoryId: '',
  minPrice: '',
  maxPrice: '',
  page: 1,
  pageSize: 10,
})
function coverOf(item: ItemVO): string | undefined {
  return item.images?.[0]?.url
}

async function loadCategories() {
  try {
    categories.value = await fetchCategories()
  } catch {
    // 分类下拉失败不阻断列表
  }
}

async function loadItems() {
  state.value = 'loading'
  errorMsg.value = ''
  try {
    const res = await fetchItems({ ...query })
    list.value = res.items
    total.value = res.total
    state.value = res.items.length === 0 ? 'empty' : 'done'
  } catch (e) {
    state.value = 'error'
    errorMsg.value = e instanceof Error ? e.message : '商品加载失败'
  }
}

function onSearch() {
  query.page = 1
  loadItems()
}

function onReset() {
  query.keyword = ''
  query.categoryId = ''
  query.minPrice = ''
  query.maxPrice = ''
  query.page = 1
  loadItems()
}

function onPageChange({ page, pageSize }: { page: number; pageSize: number }) {
  query.page = page
  query.pageSize = pageSize
  loadItems()
}

function goDetail(id: string) {
  router.push(`/items/${id}`)
}

onMounted(() => {
  loadCategories()
  loadItems()
})
</script>

<style scoped>
.filter-bar { margin-bottom: 16px; }
.price-sep { margin: 0 6px; color: #999; }
.card-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 16px; }
.item-card { cursor: pointer; }
.card-cover { height: 150px; display: flex; align-items: center; justify-content: center; background: #f5f5f5; border-radius: 6px; overflow: hidden; }
.card-cover img { width: 100%; height: 100%; object-fit: cover; }
.card-body { padding-top: 10px; }
.card-title { font-weight: 600; line-height: 1.4; margin-bottom: 6px; }
.card-price { color: #e64545; font-weight: 700; margin-bottom: 4px; }
.card-meta { color: #999; font-size: 12px; }
.pager { margin-top: 24px; display: flex; justify-content: center; }
</style>
