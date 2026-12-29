import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/Login.vue'),
      meta: { public: true },
    },
    {
      path: '/',
      component: () => import('@/layouts/MainLayout.vue'),
      children: [
        { path: '', redirect: '/items' },
        { path: 'items', name: 'ItemList', component: () => import('@/views/item/ItemList.vue'), meta: { public: true } },
        { path: 'items/:id', name: 'ItemDetail', component: () => import('@/views/item/ItemDetail.vue'), meta: { public: true } },
        {
          path: 'membership',
          name: 'MembershipCenter',
          component: () => import('@/views/membership/MembershipCenter.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
          beforeEnter: () => {
            const auth = useAuthStore()
            return auth.role === 'USER' || auth.role === 'MERCHANT' ? true : { path: '/items' }
          },
        },
      ],
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (!to.meta.public && !auth.isLoggedIn) {
    return { path: '/login' }
  }
  return true
})

export default router
