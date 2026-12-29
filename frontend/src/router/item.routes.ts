// =============================================================================
// #6 商品路由登记（草稿，并入现有 router/index.ts）
// 公开：/items、/items/:id（meta.public 保持 true，商品未登录可浏览）
// 商家：/my/items、/items/new、/items/:id/edit（需登录；角色/会员校验以后端为准）
// 注意：合并时与 #4 现有路由去重，不要覆盖已有守卫与 public 标记。
// =============================================================================
export const itemRoutes = [
  {
    path: '/items',
    name: 'ItemList',
    component: () => import('@/views/item/ItemList.vue'),
    meta: { public: true },
  },
  {
    path: '/items/:id',
    name: 'ItemDetail',
    component: () => import('@/views/item/ItemDetail.vue'),
    meta: { public: true },
  },
  {
    path: '/my/items',
    name: 'MyItems',
    component: () => import('@/views/item/MyItems.vue'),
    meta: { public: false, role: 'MERCHANT' },
  },
  {
    path: '/items/new',
    name: 'ItemCreate',
    component: () => import('@/views/item/ItemForm.vue'),
    meta: { public: false, role: 'MERCHANT' },
  },
  {
    path: '/items/:id/edit',
    name: 'ItemEdit',
    component: () => import('@/views/item/ItemForm.vue'),
    meta: { public: false, role: 'MERCHANT' },
  },
]
