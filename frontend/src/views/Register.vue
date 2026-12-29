<template>
  <div class="auth-page">
    <el-card class="auth-card">
      <h2>注册</h2>
      <el-form :model="form" label-width="80px" @submit.prevent="doRegister">
        <el-form-item label="角色">
          <el-radio-group v-model="form.role">
            <el-radio value="USER">普通用户</el-radio>
            <el-radio value="MERCHANT">商家</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="4-20 位字母、数字或下划线" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="1-30 个字符" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" show-password placeholder="6-32 位，至少包含字母和数字" />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="confirmPassword" type="password" show-password @keyup.enter="doRegister" />
        </el-form-item>
        <div class="auth-actions">
          <el-button type="primary" :loading="loading" @click="doRegister">注册</el-button>
          <router-link class="auth-link" to="/login">已有账号？去登录</router-link>
        </div>
      </el-form>
      <p class="auth-hint">商家为自助注册，无额外资质审核；管理员账号不开放注册。</p>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/auth'

const router = useRouter()
const form = reactive({ username: '', password: '', nickname: '', role: 'USER' as 'USER' | 'MERCHANT' })
const confirmPassword = ref('')
const loading = ref(false)

function validate(): string | null {
  if (!/^[A-Za-z0-9_]{4,20}$/.test(form.username.trim())) return '用户名必须为 4-20 位字母、数字或下划线'
  if (!form.nickname.trim() || form.nickname.trim().length > 30) return '昵称长度必须为 1-30 个字符'
  if (form.password.length < 6 || form.password.length > 32) return '密码长度必须为 6-32 位'
  if (!/(?=.*[A-Za-z])(?=.*\d)/.test(form.password)) return '密码必须同时包含字母和数字'
  if (form.password !== confirmPassword.value) return '两次输入的密码不一致'
  return null
}

async function doRegister() {
  const message = validate()
  if (message) {
    ElMessage.warning(message)
    return
  }
  loading.value = true
  try {
    await register({
      username: form.username.trim(),
      password: form.password,
      nickname: form.nickname.trim(),
      role: form.role,
    })
    ElMessage.success('注册成功，请登录')
    router.push('/login')
  } catch {
    // 统一错误提示由 http 拦截器处理
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-page { display: flex; justify-content: center; padding-top: 6vh; }
.auth-card { width: 460px; }
.auth-actions { display: flex; align-items: center; justify-content: space-between; padding-left: 80px; }
.auth-link { font-size: 13px; color: #409eff; text-decoration: none; }
.auth-hint { margin: 16px 0 0; color: #909399; font-size: 12px; line-height: 1.6; }
</style>
