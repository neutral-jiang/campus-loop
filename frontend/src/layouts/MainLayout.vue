<template>
  <el-container class="main-layout">
    <el-header class="main-header">
      <div class="logo">校园环线</div>
      <el-menu mode="horizontal" :router="true" class="main-menu">
        <el-menu-item index="/items">商品广场</el-menu-item>
        <el-menu-item v-if="auth.role === 'USER' || auth.role === 'MERCHANT'" index="/membership">会员中心</el-menu-item>
      </el-menu>
      <div class="user-area">
        <span v-if="auth.nickname">{{ auth.nickname }}</span>
        <el-button v-if="auth.isLoggedIn" size="small" @click="onLogout">退出登录</el-button>
        <el-button v-else size="small" type="primary" @click="router.push('/login')">登录</el-button>
      </div>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

function onLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.main-layout { min-height: 100vh; }
.main-header { display: flex; align-items: center; gap: 24px; border-bottom: 1px solid #eee; }
.logo { font-weight: 700; font-size: 18px; }
.main-menu { flex: 1; border-bottom: none; }
.user-area { display: flex; align-items: center; gap: 12px; }
</style>
