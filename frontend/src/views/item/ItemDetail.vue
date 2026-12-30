<template>
  <div class="item-detail">
    <StateBlock v-if="state === 'loading'" type="loading" />
    <StateBlock v-else-if="state === '404'" type="404" description="商品不存在或已下架" />
    <StateBlock v-else-if="state === '403'" type="403" description="无权查看该商品" />
    <StateBlock v-else-if="state === 'error'" type="error" :description="errorMsg" />

    <div v-else-if="item" class="detail-wrap">
      <el-row :gutter="24">
        <el-col :span="12">
          <el-image class="main-image" :src="currentImage" fit="cover" :preview-src-list="imageList" />
          <div v-if="item.images.length > 1" class="thumbs">
            <div
              v-for="(img, i) in item.images"
              :key="img.id"
              class="thumb"
              :class="{ active: i === activeIdx }"
              @click="activeIdx = i"
            >
              <img :src="img.url" alt="" />
            </div>
          </div>
        </el-col>

        <el-col :span="12">
          <h2 class="title">{{ item.title }}</h2>
          <div class="price">¥{{ item.price }}</div>
          <div class="meta">分类：{{ item.categoryName }} ｜ 状态：{{ ITEM_STATUS_LABEL[item.status] }}</div>
          <el-divider />
          <div class="desc" v-html="sanitizedDescription"></div>
          <el-divider />
          <div class="actions">
            <el-button v-if="canContact" type="primary" :loading="contacting" @click="onContact">咨询卖家</el-button>
            <el-button v-if="canBuy" type="success" :loading="buying" @click="onBuy">立即下单</el-button>
          </div>
          <SellerReputationSummary :seller-id="item.sellerId" />
        </el-col>
      </el-row>
      <section class="item-reviews">
        <h3>商品评价</h3>
        <ReviewList :item-id="item.id" />
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchItemDetail } from '@/api/item'
import { createConversation } from '@/api/chat'
import { createOrder } from '@/api/order'
import { useAuthStore } from '@/stores/auth'
import StateBlock from '@/components/common/StateBlock.vue'
import ReviewList from '@/components/review/ReviewList.vue'
import SellerReputationSummary from '@/components/review/SellerReputationSummary.vue'
import { ITEM_STATUS_LABEL, type ItemVO } from '@/types/item'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const item = ref<ItemVO | null>(null)
const state = ref<'loading' | '404' | '403' | 'error' | 'done'>('loading')
const errorMsg = ref('')
const activeIdx = ref(0)
const buying = ref(false)
const contacting = ref(false)

const imageList = computed(() => item.value?.images.map((i) => i.url) ?? [])
const currentImage = computed(() => imageList.value[activeIdx.value])

// 前端展示前做最小兜底清洗：去除 script/事件属性。真正的危险 HTML 过滤以后端为准。
const sanitizedDescription = computed(() => {
  if (!item.value) return ''
  return item.value.descriptionHtml
    .replace(/<script[\s\S]*?<\/script>/gi, '')
    .replace(/\son\w+="[^"]*"/gi, '')
})

const canBuy = computed(() => item.value?.status === 'ON_SALE' && auth.role === 'USER')
const canContact = computed(() => item.value?.status === 'ON_SALE' && auth.role === 'USER')

async function load() {
  const id = String(route.params.id)
  state.value = 'loading'
  try {
    const detail = await fetchItemDetail(id)
    item.value = detail
    state.value = 'done'
  } catch (e: any) {
    const status = e?.response?.status
    if (status === 404) state.value = '404'
    else if (status === 403) state.value = '403'
    else {
      state.value = 'error'
      errorMsg.value = e instanceof Error ? e.message : '商品加载失败'
    }
  }
}

async function onContact() {
  if (!item.value || contacting.value) return
  if (!auth.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (auth.role !== 'USER') {
    ElMessage.warning('仅普通用户可以咨询卖家')
    return
  }
  contacting.value = true
  try {
    const conversation = await createConversation(item.value.id)
    router.push(`/messages/${conversation.id}`)
  } catch {
    // 统一请求拦截器已展示后端错误（如商品已下架、会话创建失败等）。
  } finally {
    contacting.value = false
  }
}
async function onBuy() {
  if (!item.value || buying.value) return
  if (!auth.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (auth.role !== 'USER') {
    ElMessage.warning('仅普通用户可以下单')
    return
  }
  buying.value = true
  try {
    const order = await createOrder({ itemId: item.value.id })
    ElMessage.success('下单成功，等待商家确认')
    router.push(`/orders/${order.id}`)
  } catch {
    // 统一请求拦截器已展示后端错误（如非会员、商品已锁定等）。
  } finally {
    buying.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.detail-wrap { max-width: 960px; margin: 0 auto; }
.main-image { width: 100%; height: 360px; border-radius: 8px; background: #f5f5f5; }
.thumbs { display: flex; gap: 8px; margin-top: 10px; }
.thumb { width: 64px; height: 64px; border-radius: 6px; overflow: hidden; border: 2px solid transparent; cursor: pointer; }
.thumb.active { border-color: #409eff; }
.thumb img { width: 100%; height: 100%; object-fit: cover; }
.title { margin: 0 0 12px; }
.price { color: #e64545; font-size: 24px; font-weight: 700; margin-bottom: 10px; }
.meta { color: #666; }
.desc { line-height: 1.8; color: #333; }
.actions { display: flex; gap: 12px; }
.item-reviews { margin-top: 32px; padding-top: 8px; border-top: 1px solid #ebeef5; }
.item-reviews h3 { margin: 20px 0 4px; }
</style>
