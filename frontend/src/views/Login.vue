<template>
  <div class="login-page">
    <el-card class="login-card">
      <h2>登录</h2>
      <el-form label-width="70px">
        <el-form-item label="用户名"><el-input v-model="username" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="password" type="password" /></el-form-item>
        <el-button type="primary" @click="doLogin">登录（接口待 A 域提供）</el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
const router = useRouter()
const username = ref('')
const password = ref('')
function doLogin() {
  // 登录接口由郭浚文 #5 提供，联调时接入 auth.setLogin
  router.push('/items')
}
</script>

<style scoped>
.login-page { display: flex; justify-content: center; padding-top: 10vh; }
.login-card { width: 360px; }
</style>
