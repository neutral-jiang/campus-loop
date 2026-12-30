import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore, type Role } from '@/stores/auth'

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
      path: '/register',
      name: 'Register',
      component: () => import('@/views/Register.vue'),
      meta: { public: true },
    },
    {
      path: '/',
      component: () => import('@/layouts/MainLayout.vue'),
      children: [
        {
          path: '',
          redirect: '/items',
        },
        {
          path: 'items',
          name: 'ItemList',
          component: () => import('@/views/item/ItemList.vue'),
          meta: { public: true },
        },
        {
          path: 'items/:id',
          name: 'ItemDetail',
          component: () => import('@/views/item/ItemDetail.vue'),
          meta: { public: true },
        },
        {
          path: 'membership',
          name: 'MembershipCenter',
          component: () => import('@/views/membership/MembershipCenter.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
        },
        {
          path: 'messages',
          name: 'ChatList',
          component: () => import('@/views/chat/ChatList.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
        },
        {
          path: 'messages/:id',
          name: 'ChatDetail',
          component: () => import('@/views/chat/ChatDetail.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
        },
        {
          path: 'orders',
          name: 'OrderList',
          component: () => import('@/views/order/OrderList.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
        },
        {
          path: 'orders/:id',
          name: 'OrderDetail',
          component: () => import('@/views/order/OrderDetail.vue'),
          meta: { roles: ['USER', 'MERCHANT'] },
        },
        {
          path: 'sellers/:sellerId',
          name: 'SellerReviews',
          component: () => import('@/views/review/SellerReviews.vue'),
          meta: { public: true },
        },
        {
          path: 'my/reviews',
          name: 'MyReviews',
          component: () => import('@/views/review/MyReviews.vue'),
          meta: { roles: ['USER'] },
        },
        {
          path: 'orders/:orderId/review',
          name: 'ReviewSubmit',
          component: () => import('@/views/review/ReviewSubmit.vue'),
          meta: { roles: ['USER'] },
        },
        {
          path: 'announcements',
          name: 'AnnouncementList',
          component: () => import('@/views/announcement/AnnouncementList.vue'),
          meta: { public: true },
        },
        {
          path: 'announcements/:id',
          name: 'AnnouncementDetail',
          component: () => import('@/views/announcement/AnnouncementDetail.vue'),
          meta: { public: true },
        },
        {
          path: 'admin',
          redirect: '/admin/users',
          meta: { roles: ['ADMIN'] },
        },
        {
          path: 'admin/users',
          name: 'AdminUsers',
          component: () => import('@/views/admin/AdminUsers.vue'),
          meta: { roles: ['ADMIN'] },
        },
        {
          path: 'admin/announcements',
          name: 'AdminAnnouncements',
          component: () => import('@/views/admin/AdminAnnouncements.vue'),
          meta: { roles: ['ADMIN'] },
        },
        {
          path: 'admin/analytics',
          name: 'AdminAnalytics',
          component: () => import('@/views/admin/AdminAnalytics.vue'),
          meta: { roles: ['ADMIN'] },
        },
        {
          path: 'my/items',
          name: 'MyItems',
          component: () => import('@/views/item/MyItems.vue'),
          meta: { roles: ['MERCHANT'] },
        },
        {
          path: 'items/new',
          name: 'ItemCreate',
          component: () => import('@/views/item/ItemForm.vue'),
          meta: { roles: ['MERCHANT'] },
        },
        {
          path: 'items/:id/edit',
          name: 'ItemEdit',
          component: () => import('@/views/item/ItemForm.vue'),
          meta: { roles: ['MERCHANT'] },
        },
      ],
    },
    {
      path: '/403',
      name: 'Forbidden',
      component: () => import('@/views/error/StatePage.vue'),
      props: { type: '403', description: '无权限访问该页面' },
      meta: { public: true },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'NotFound',
      component: () => import('@/views/error/StatePage.vue'),
      props: { type: '404', description: '页面不存在' },
      meta: { public: true },
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    return true
  }

  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  const roles = to.meta.roles as Role[] | undefined
  if (roles && roles.length > 0 && !roles.includes(auth.role as Role)) {
    return { path: '/403' }
  }

  return true
})

export default router
