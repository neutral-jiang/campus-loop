<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <h2>登录</h2>
      <el-form :model="form" label-width="70px" @submit.prevent="doLogin">
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="4-20 位字母、数字或下划线" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password autocomplete="current-password" @keyup.enter="doLogin" />
        </el-form-item>
        <div class="auth-actions">
          <el-button type="primary" :loading="loading" @click="doLogin">登录</el-button>
          <router-link class="auth-link" to="/register">没有账号？去注册</router-link>
        </div>
      </el-form>
      <p class="auth-hint">演示账号：student_demo / merchant_demo / admin，密码 Campus@123（仅本地演示）。</p>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '@/api/auth'
import { useAuthStore, type Role } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const form = reactive({ username: '', password: '' })
const loading = ref(false)

async function doLogin() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const result = await login({ username: form.username.trim(), password: form.password })
    auth.setLogin({
      token: result.token,
      userId: result.user.id,
      nickname: result.user.nickname,
      role: result.user.role as Role,
    })
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect.startsWith('/')) {
      router.push(redirect)
    } else {
      router.push(result.user.role === 'ADMIN' ? '/admin/users' : '/items')
    }
  } catch {
    // 统一错误提示由 http 拦截器处理
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page { display: flex; justify-content: center; padding-top: 8vh; }
.auth-card { width: 420px; }
.auth-actions { display: flex; align-items: center; justify-content: space-between; padding-left: 70px; }
.auth-link { font-size: 13px; color: #409eff; text-decoration: none; }
.auth-hint { margin: 16px 0 0; color: #909399; font-size: 12px; line-height: 1.6; }
</style>
