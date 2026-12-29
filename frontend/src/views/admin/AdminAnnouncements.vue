<template>
  <div class="admin-page">
    <div class="page-head">
      <h2>公告管理</h2>
      <div>
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" @click="openCreate">新建公告</el-button>
      </div>
    </div>

    <el-form :inline="true" class="filters">
      <el-form-item label="状态">
        <el-select v-model="statusFilter" placeholder="全部" clearable style="width: 130px" @change="onFilterChange">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已发布" value="PUBLISHED" />
        </el-select>
      </el-form-item>
    </el-form>

    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="error" type="error" description="公告列表加载失败，请稍后重试" />
    <StateBlock v-else-if="items.length === 0" type="empty" description="暂无公告，点击“新建公告”创建" />
    <template v-else>
      <el-table :data="items" stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag :type="row.type === 'NEWS' ? 'success' : 'primary'" size="small">
              {{ row.type === 'NEWS' ? '新闻' : '公告' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'" size="small">
              {{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="publishedAt" label="发布时间" min-width="165" />
        <el-table-column prop="updatedAt" label="更新时间" min-width="165" />
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 'DRAFT'" type="success" link @click="publishItem(row)">发布</el-button>
            <el-button v-else type="warning" link @click="unpublishItem(row)">下架</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-wrap">
        <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
      </div>
    </template>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑公告' : '新建公告'" width="620px">
      <el-form :model="form" label-width="70px">
        <el-form-item label="类型">
          <el-radio-group v-model="form.type">
            <el-radio value="ANNOUNCEMENT">公告</el-radio>
            <el-radio value="NEWS">新闻</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="1-100 个字符" />
        </el-form-item>
        <el-form-item label="摘要">
          <el-input v-model="form.summary" maxlength="300" show-word-limit placeholder="可选，最多 300 个字符" />
        </el-form-item>
        <el-form-item label="正文">
          <el-input v-model="form.content" type="textarea" :rows="8" maxlength="5000" show-word-limit placeholder="纯文本公告正文" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import {
  createAnnouncement,
  listAdminAnnouncements,
  publishAnnouncement,
  unpublishAnnouncement,
  updateAnnouncement,
  type AnnouncementDetail,
  type AnnouncementType,
} from '@/api/content'

const items = ref<AnnouncementDetail[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const statusFilter = ref('')
const loading = ref(false)
const error = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<string | null>(null)
const form = reactive({ title: '', summary: '', content: '', type: 'ANNOUNCEMENT' as AnnouncementType })

async function load() {
  loading.value = true
  error.value = false
  try {
    const result = await listAdminAnnouncements({
      status: statusFilter.value || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    items.value = result.items
    total.value = result.total
  } catch {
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

function resetForm() {
  form.title = ''
  form.summary = ''
  form.content = ''
  form.type = 'ANNOUNCEMENT'
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: AnnouncementDetail) {
  editingId.value = row.id
  form.title = row.title
  form.summary = row.summary || ''
  form.content = row.content
  form.type = row.type
  dialogVisible.value = true
}

async function saveItem() {
  const title = form.title.trim()
  const content = form.content.trim()
  if (!title || title.length > 100) {
    ElMessage.warning('标题长度必须为 1-100 个字符')
    return
  }
  if (!content || content.length > 5000) {
    ElMessage.warning('正文长度必须为 1-5000 个字符')
    return
  }
  const payload = {
    title,
    summary: form.summary.trim() || undefined,
    content,
    type: form.type,
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateAnnouncement(editingId.value, payload)
      ElMessage.success('公告已更新')
    } else {
      await createAnnouncement(payload)
      ElMessage.success('草稿已创建')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 统一错误提示由 http 拦截器处理
  } finally {
    saving.value = false
  }
}

async function publishItem(row: AnnouncementDetail) {
  try {
    await publishAnnouncement(row.id)
    ElMessage.success('已发布')
    await load()
  } catch {
    // 统一错误提示由 http 拦截器处理
  }
}

async function unpublishItem(row: AnnouncementDetail) {
  try {
    await unpublishAnnouncement(row.id)
    ElMessage.success('已下架')
    await load()
  } catch {
    // 统一错误提示由 http 拦截器处理
  }
}

onMounted(load)
</script>

<style scoped>
.admin-page { max-width: 1280px; margin: 0 auto; }
.page-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
.page-head h2 { margin: 0; }
.filters { margin-bottom: 8px; }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 16px; }
</style>
