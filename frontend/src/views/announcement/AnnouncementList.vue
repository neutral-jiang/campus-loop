<template>
  <div class="announcement-page">
    <div class="page-head">
      <h2>公告与新闻</h2>
      <el-select v-model="typeFilter" placeholder="全部类型" clearable style="width: 160px" @change="onFilterChange">
        <el-option label="全部类型" value="" />
        <el-option label="公告" value="ANNOUNCEMENT" />
        <el-option label="新闻" value="NEWS" />
      </el-select>
    </div>

    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="error" type="error" description="公告加载失败，请稍后重试" />
    <StateBlock v-else-if="items.length === 0" type="empty" description="暂无已发布公告" />
    <template v-else>
      <el-card v-for="item in items" :key="item.id" class="announcement-card" shadow="hover">
        <div class="card-head">
          <h3>{{ item.title }}</h3>
          <el-tag size="small" :type="item.type === 'NEWS' ? 'success' : 'primary'">{{ typeText(item.type) }}</el-tag>
        </div>
        <p v-if="item.summary" class="summary">{{ item.summary }}</p>
        <div class="card-foot">
          <span class="time">{{ item.publishedAt || '' }}</span>
          <el-button type="primary" link @click="router.push(`/announcements/${item.id}`)">查看详情</el-button>
        </div>
      </el-card>
      <div class="pagination-wrap">
        <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import { listPublicAnnouncements, type AnnouncementSummary } from '@/api/content'

const router = useRouter()
const items = ref<AnnouncementSummary[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const typeFilter = ref('')
const loading = ref(false)
const error = ref(false)

function typeText(type: string) {
  return type === 'NEWS' ? '新闻' : '公告'
}

async function load() {
  loading.value = true
  error.value = false
  try {
    const result = await listPublicAnnouncements({
      type: typeFilter.value || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    items.value = result.items
    total.value = result.total
  } catch (err) {
    if (!axios.isAxiosError(err)) console.error(err)
    error.value = true
  } finally {
    loading.value = false
  }
}

function onFilterChange() {
  page.value = 1
  load()
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  load()
}

onMounted(load)
</script>

<style scoped>
.announcement-page { max-width: 960px; margin: 0 auto; }
.page-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; }
.page-head h2 { margin: 0; }
.announcement-card { margin-bottom: 12px; }
.card-head { display: flex; align-items: center; gap: 10px; }
.card-head h3 { margin: 0; font-size: 17px; flex: 1; }
.summary { color: #606266; margin: 10px 0; line-height: 1.6; }
.card-foot { display: flex; align-items: center; justify-content: space-between; color: #909399; font-size: 12px; }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 16px; }
</style>
