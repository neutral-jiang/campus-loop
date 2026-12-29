<template>
  <div class="my-items">
    <div class="my-head">
      <h3>我的商品</h3>
      <el-button type="primary" @click="router.push('/items/new')">发布商品</el-button>
    </div>

    <StateBlock v-if="state === 'loading'" type="loading" />
    <StateBlock v-else-if="state === 'error'" type="error" :description="errorMsg" />
    <StateBlock v-else-if="state === 'empty'" type="empty" description="还没有发布过商品" />

    <el-table v-else :data="list" border>
      <el-table-column label="封面" width="90">
        <template #default="{ row }: { row: ItemVO }">
          <img v-if="row.images[0]" :src="row.images[0].url" class="cover" />
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="180" />
      <el-table-column prop="price" label="价格" width="100" />
      <el-table-column label="分类" width="110">
        <template #default="{ row }: { row: ItemVO }">{{ row.categoryName }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }: { row: ItemVO }">
          <el-tag :type="statusTagType(row.status)">{{ ITEM_STATUS_LABEL[row.status] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }: { row: ItemVO }">
          <el-button link type="primary" @click="router.push(`/items/${row.id}`)">查看</el-button>
          <el-button link type="primary" :disabled="!editable(row)" @click="router.push(`/items/${row.id}/edit`)">编辑</el-button>
          <el-button
            link
            :type="row.status === 'OFF_SHELF' ? 'success' : 'warning'"
            :disabled="!editable(row)"
            @click="onToggleShelf(row)"
          >
            {{ row.status === 'OFF_SHELF' ? '重新上架' : '下架' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="total > 0" class="pager">
      <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchMyItems, changeItemStatus } from '@/api/item'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import { ITEM_STATUS_LABEL, type ItemVO } from '@/types/item'

const router = useRouter()
const list = ref<ItemVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const state = ref<'loading' | 'empty' | 'error' | 'done'>('loading')
const errorMsg = ref('')

// LOCKED/SOLD 不可编辑、上下架；仅 ON_SALE ↔ OFF_SHELF 由商家执行
function editable(row: ItemVO): boolean {
  return row.status === 'ON_SALE' || row.status === 'OFF_SHELF'
}

function statusTagType(status: ItemVO['status']): 'success' | 'warning' | 'info' | 'danger' {
  const map: Record<ItemVO['status'], 'success' | 'warning' | 'info' | 'danger'> = {
    ON_SALE: 'success',
    LOCKED: 'warning',
    SOLD: 'info',
    OFF_SHELF: 'danger',
  }
  return map[status]
}

async function load() {
  state.value = 'loading'
  errorMsg.value = ''
  try {
    const res = await fetchMyItems({ page: page.value, pageSize: pageSize.value })
    list.value = res.items
    total.value = res.total
    state.value = res.items.length === 0 ? 'empty' : 'done'
  } catch (e) {
    state.value = 'error'
    errorMsg.value = e instanceof Error ? e.message : '加载失败'
  }
}

async function onToggleShelf(row: ItemVO) {
  const toOff = row.status === 'ON_SALE'
  await ElMessageBox.confirm(toOff ? '确认下架该商品？' : '确认重新上架该商品？', '提示', { type: 'warning' })
  try {
    await changeItemStatus(row.id, toOff ? 'OFF_SHELF' : 'ON_SALE')
    ElMessage.success(toOff ? '已下架' : '已上架')
    load()
  } catch {
    // 拦截器已提示
  }
}

function onPageChange({ page: p, pageSize: ps }: { page: number; pageSize: number }) {
  page.value = p
  pageSize.value = ps
  load()
}

onMounted(load)
</script>

<style scoped>
.my-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.cover { width: 64px; height: 64px; object-fit: cover; border-radius: 6px; }
.pager { margin-top: 20px; display: flex; justify-content: center; }
</style>
