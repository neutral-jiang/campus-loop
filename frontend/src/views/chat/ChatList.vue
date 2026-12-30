<template>
  <div class="chat-list-page">
    <div class="page-head">
      <div>
        <h2>站内信</h2>
        <p>与买家或商品所属商家沟通交易细节；对话页每 3 秒刷新消息，会话列表可手动刷新。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新</el-button>
    </div>

    <StateBlock v-if="loading" type="loading" />
    <StateBlock v-else-if="errorMsg" type="error" :description="errorMsg" />
    <el-empty v-else-if="!conversations.length" description="暂无会话，可在商品详情咨询卖家" />
    <template v-else>
      <div class="conversation-list">
        <el-card
          v-for="conversation in conversations"
          :key="conversation.id"
          shadow="hover"
          class="conversation-card"
          @click="router.push(`/messages/${conversation.id}`)"
        >
          <div class="conversation-row">
            <el-image
              v-if="conversation.coverUrl"
              :src="conversation.coverUrl"
              fit="cover"
              class="item-cover"
            />
            <div class="conversation-main">
              <div class="conversation-title">
                <span class="item-title">{{ conversation.itemTitle || '商品已下架' }}</span>
                <el-tag v-if="conversation.unreadCount > 0" type="danger" size="small" round>
                  {{ conversation.unreadCount }} 条未读
                </el-tag>
              </div>
              <div class="counterpart">
                对方：{{ conversation.counterpart.nickname || `用户 ${conversation.counterpart.id}` }}
              </div>
              <div class="last-message">{{ conversation.lastMessage || '还没有消息，点击开始聊天' }}</div>
            </div>
            <div class="last-time">{{ conversation.lastMessageAt || '' }}</div>
          </div>
        </el-card>
      </div>

      <div v-if="total > 0" class="pager">
        <CommonPagination :page="page" :page-size="pageSize" :total="total" @change="onPageChange" />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchConversations } from '@/api/chat'
import CommonPagination from '@/components/common/CommonPagination.vue'
import StateBlock from '@/components/common/StateBlock.vue'
import type { ConversationVO } from '@/types/chat'

const router = useRouter()
const conversations = ref<ConversationVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const errorMsg = ref('')

async function load() {
  loading.value = true
  errorMsg.value = ''
  try {
    const result = await fetchConversations(page.value, pageSize.value)
    conversations.value = result.items
    total.value = result.total
  } catch (e: any) {
    conversations.value = []
    total.value = 0
    errorMsg.value = e?.response?.data?.message || '会话加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function onPageChange(change: { page: number; pageSize: number }) {
  page.value = change.page
  pageSize.value = change.pageSize
  load()
}

onMounted(load)
</script>

<style scoped>
.chat-list-page { max-width: 960px; margin: 0 auto; }
.page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
.page-head h2 { margin: 0 0 6px; }
.page-head p { margin: 0; color: #909399; font-size: 13px; }
.conversation-list { display: flex; flex-direction: column; gap: 12px; }
.conversation-card { cursor: pointer; }
.conversation-row { display: flex; align-items: center; gap: 14px; }
.item-cover { width: 72px; height: 72px; border-radius: 8px; flex-shrink: 0; background: #f5f7fa; }
.conversation-main { flex: 1; min-width: 0; }
.conversation-title { display: flex; align-items: center; gap: 10px; }
.item-title { font-size: 16px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.counterpart { margin-top: 6px; color: #606266; font-size: 13px; }
.last-message { margin-top: 6px; color: #909399; font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.last-time { color: #909399; font-size: 12px; white-space: nowrap; }
.pager { display: flex; justify-content: center; margin-top: 16px; }
</style>
