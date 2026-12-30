<template>
  <el-container class="main-layout">
    <el-header class="main-header">
      <div class="logo" @click="router.push('/items')">校园环线</div>
      <el-menu mode="horizontal" :router="true" :default-active="activeMenu" class="main-menu">
        <el-menu-item index="/items">商品广场</el-menu-item>
        <el-menu-item v-if="auth.role === 'USER' || auth.role === 'MERCHANT'" index="/membership">会员中心</el-menu-item>
        <el-menu-item index="/announcements">公告</el-menu-item>
        <el-menu-item v-if="auth.role === 'USER' || auth.role === 'MERCHANT'" index="/messages">站内信</el-menu-item>
        <el-menu-item v-if="auth.role === 'USER' || auth.role === 'MERCHANT'" index="/orders">
          {{ auth.role === 'MERCHANT' ? '订单管理' : '我的订单' }}
        </el-menu-item>
        <el-menu-item v-if="auth.role === 'USER'" index="/my/reviews">订单评价</el-menu-item>
        <template v-if="auth.role === 'ADMIN'">
          <el-menu-item index="/admin/users">用户管理</el-menu-item>
          <el-menu-item index="/admin/announcements">公告管理</el-menu-item>
          <el-menu-item index="/admin/analytics">运营看板</el-menu-item>
        </template>
      </el-menu>
      <div class="user-area">
        <template v-if="auth.isLoggedIn">
          <span class="nickname">{{ auth.nickname }}</span>
          <el-tag size="small" :type="roleTagType">{{ roleText }}</el-tag>
          <el-button size="small" @click="onLogout">退出登录</el-button>
        </template>
        <el-button v-else size="small" type="primary" @click="router.push('/login')">登录</el-button>
      </div>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const activeMenu = computed(() => {
  if (route.path.startsWith('/my/reviews')) return '/my/reviews'
  if (route.path.startsWith('/orders/') && route.path.endsWith('/review')) return '/my/reviews'
  if (route.path.startsWith('/orders')) return '/orders'
  if (route.path.startsWith('/messages')) return '/messages'
  if (route.path.startsWith('/admin/users')) return '/admin/users'
  if (route.path.startsWith('/admin/announcements')) return '/admin/announcements'
  if (route.path.startsWith('/admin/analytics')) return '/admin/analytics'
  if (route.path.startsWith('/announcements')) return '/announcements'
  if (route.path.startsWith('/membership')) return '/membership'
  return '/items'
})

const roleText = computed(() => {
  if (auth.role === 'ADMIN') return '管理员'
  if (auth.role === 'MERCHANT') return '商家'
  if (auth.role === 'USER') return '普通用户'
  return ''
})

const roleTagType = computed(() => {
  if (auth.role === 'ADMIN') return 'danger'
  if (auth.role === 'MERCHANT') return 'success'
  return 'primary'
})

function onLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.main-layout { min-height: 100vh; }
.main-header { display: flex; align-items: center; gap: 24px; border-bottom: 1px solid #eee; }
.logo { font-weight: 700; font-size: 18px; cursor: pointer; white-space: nowrap; }
.main-menu { flex: 1; border-bottom: none; }
.user-area { display: flex; align-items: center; gap: 10px; white-space: nowrap; }
.nickname { font-size: 13px; color: #606266; }
</style>
