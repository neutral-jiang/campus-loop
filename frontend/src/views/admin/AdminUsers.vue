<template>
  <div class="admin-page">
    <div class="page-head">
      <h2>用户与商家管理</h2>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-form :inline="true" :model="filters" class="filters">
      <el-form-item label="关键词">
        <el-input v-model="filters.keyword" placeholder="用户名或昵称" clearable @keyup.enter="search" />
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="filters.role" placeholder="全部" clearable style="width: 120px">
          <el-option label="普通用户" value="USER" />
          <el-option label="商家" value="MERCHANT" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filters.status" placeholder="全部" clearable style="width: 120px">
          <el-option label="启用" value="ACTIVE" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>

    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="error" type="error" description="用户列表加载失败，请稍后重试" />
    <StateBlock v-else-if="items.length === 0" type="empty" description="没有符合条件的用户或商家" />
    <template v-else>
      <el-table :data="items" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="用户名" min-width="140" />
        <el-table-column prop="nickname" label="昵称" min-width="140" />
        <el-table-column label="角色" width="100">
          <template #default="{ row }">
            <el-tag :type="row.role === 'MERCHANT' ? 'success' : 'primary'" size="small">
              {{ row.role === 'MERCHANT' ? '商家' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
              {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="注册时间" min-width="165" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-wrap">
        <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
      </div>
    </template>

    <el-dialog v-model="dialogVisible" title="编辑用户/商家" width="460px">
      <el-form label-width="80px">
        <el-form-item label="用户名">
          <el-input :model-value="editing?.username || ''" disabled />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="editForm.nickname" maxlength="30" show-word-limit />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="editForm.status">
            <el-radio value="ACTIVE">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <p class="dialog-hint">停用后该账号旧 Token 立即失效、无法登录；重新启用后恢复。管理员账号不在此维护。</p>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import StateBlock from '@/components/common/StateBlock.vue'
import CommonPagination from '@/components/common/CommonPagination.vue'
import { listUsers, updateUser, type AdminUserVO, type UserStatus } from '@/api/user'

const filters = reactive({ keyword: '', role: '', status: '' })
const items = ref<AdminUserVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const error = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref<AdminUserVO | null>(null)
const editForm = reactive<{ nickname: string; status: UserStatus }>({ nickname: '', status: 'ACTIVE' })

async function load() {
  loading.value = true
  error.value = false
  try {
    const result = await listUsers({
      keyword: filters.keyword.trim() || undefined,
      role: filters.role || undefined,
      status: filters.status || undefined,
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

function search() {
  page.value = 1
  load()
}

function reset() {
  filters.keyword = ''
  filters.role = ''
  filters.status = ''
  page.value = 1
  load()
}

function onPageChange(payload: { page: number; pageSize: number }) {
  page.value = payload.page
  pageSize.value = payload.pageSize
  load()
}

function openEdit(row: AdminUserVO) {
  editing.value = row
  editForm.nickname = row.nickname
  editForm.status = row.status
  dialogVisible.value = true
}

async function saveEdit() {
  if (!editing.value) return
  const nickname = editForm.nickname.trim()
  if (!nickname || nickname.length > 30) {
    ElMessage.warning('昵称长度必须为 1-30 个字符')
    return
  }
  saving.value = true
  try {
    await updateUser(editing.value.id, { nickname, status: editForm.status })
    ElMessage.success('保存成功')
    dialogVisible.value = false
    await load()
  } catch {
    // 统一错误提示由 http 拦截器处理
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.admin-page { max-width: 1200px; margin: 0 auto; }
.page-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
.page-head h2 { margin: 0; }
.filters { margin-bottom: 8px; }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 16px; }
.dialog-hint { margin: 0 0 0 80px; color: #909399; font-size: 12px; line-height: 1.6; }
</style>
