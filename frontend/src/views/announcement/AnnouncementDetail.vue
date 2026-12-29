<template>
  <div class="announcement-detail-page">
    <el-button link @click="router.push('/announcements')">← 返回公告列表</el-button>
    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="notFound" type="404" description="公告不存在或已下架" />
    <StateBlock v-else-if="error" type="error" description="公告加载失败，请稍后重试" />
    <el-card v-else-if="detail" class="detail-card">
      <h1>{{ detail.title }}</h1>
      <div class="meta">
        <el-tag size="small" :type="detail.type === 'NEWS' ? 'success' : 'primary'">{{ detail.type === 'NEWS' ? '新闻' : '公告' }}</el-tag>
        <span>{{ detail.publishedAt }}</span>
      </div>
      <p v-if="detail.summary" class="summary">{{ detail.summary }}</p>
      <el-divider />
      <div class="content">{{ detail.content }}</div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import axios from 'axios'
import StateBlock from '@/components/common/StateBlock.vue'
import { getPublicAnnouncement, type AnnouncementDetail } from '@/api/content'

const router = useRouter()
const route = useRoute()
const detail = ref<AnnouncementDetail | null>(null)
const loading = ref(false)
const error = ref(false)
const notFound = ref(false)

async function load() {
  loading.value = true
  error.value = false
  notFound.value = false
  try {
    detail.value = await getPublicAnnouncement(String(route.params.id))
  } catch (err) {
    if (axios.isAxiosError(err) && err.response?.status === 404) {
      notFound.value = true
    } else {
      error.value = true
    }
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.announcement-detail-page { max-width: 860px; margin: 0 auto; }
.detail-card { margin-top: 12px; padding: 8px 12px; }
.detail-card h1 { margin: 0 0 12px; font-size: 26px; line-height: 1.4; }
.meta { display: flex; align-items: center; gap: 12px; color: #909399; font-size: 13px; }
.summary { margin: 16px 0 0; color: #606266; font-size: 15px; line-height: 1.7; }
.content { white-space: pre-wrap; word-break: break-word; line-height: 1.9; color: #303133; font-size: 15px; }
</style>
