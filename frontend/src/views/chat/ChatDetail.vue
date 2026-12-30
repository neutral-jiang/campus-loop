<template>
  <div class="chat-detail-page">
    <div class="page-head">
      <el-button @click="router.push('/messages')">返回站内信</el-button>
      <div v-if="conversation" class="head-main">
        <h2>{{ conversation.counterpart.nickname || `用户 ${conversation.counterpart.id}` }}</h2>
        <p>{{ conversation.itemTitle || '商品已下架' }} · 每 3 秒自动刷新</p>
      </div>
    </div>

    <StateBlock v-if="state === 'loading'" type="loading" />
    <StateBlock v-else-if="state === '403'" type="403" description="无权访问该会话" />
    <StateBlock v-else-if="state === '404'" type="404" description="会话不存在" />
    <StateBlock v-else-if="state === 'error'" type="error" :description="errorMsg" />

    <div v-else-if="conversation" class="chat-shell">
      <div ref="messageBox" class="message-box">
        <div v-if="hasEarlier" class="earlier">
          <el-button link type="primary" :loading="loadingEarlier" @click="loadEarlier">
            加载更早消息
          </el-button>
        </div>
        <el-empty v-if="!messages.length" description="还没有消息，说点什么吧" />
        <div
          v-for="message in messages"
          :key="message.id"
          class="message-row"
          :class="{ mine: isMine(message) }"
        >
          <div class="bubble">{{ message.content }}</div>
          <div class="message-time">{{ message.createdAt }}</div>
        </div>
      </div>

      <div class="composer">
        <el-input
          v-model="draft"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          resize="none"
          placeholder="输入消息（1-1000 字）"
        />
        <el-button type="primary" :loading="sending" :disabled="!canSend" @click="send">
          发送
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  fetchConversation,
  fetchMessages,
  markConversationRead,
  sendMessage,
} from '@/api/chat'
import StateBlock from '@/components/common/StateBlock.vue'
import { useAuthStore } from '@/stores/auth'
import type { ConversationVO, MessageVO } from '@/types/chat'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const conversationId = String(route.params.id)

const state = ref<'loading' | '403' | '404' | 'error' | 'done'>('loading')
const errorMsg = ref('')
const conversation = ref<ConversationVO | null>(null)
const messages = ref<MessageVO[]>([])
const total = ref(0)
const loadedPage = ref(1)
const draft = ref('')
const sending = ref(false)
const loadingEarlier = ref(false)
const polling = ref(false)
const pollFailures = ref(0)
let pollTimer: number | undefined
let disposed = false
const messageBox = ref<HTMLElement | null>(null)

const hasEarlier = computed(() => total.value > messages.value.length)
const canSend = computed(() => draft.value.trim().length > 0 && !sending.value)

function sortMessages(items: MessageVO[]) {
  return [...items].sort((a, b) => {
    const byTime = a.createdAt.localeCompare(b.createdAt)
    return byTime !== 0 ? byTime : Number(a.id) - Number(b.id)
  })
}

function mergeMessages(incoming: MessageVO[]) {
  const merged = new Map(messages.value.map((message) => [message.id, message]))
  incoming.forEach((message) => merged.set(message.id, message))
  messages.value = sortMessages([...merged.values()])
}

function isMine(message: MessageVO) {
  return message.senderId === auth.userId
}

async function markIncomingRead(items: MessageVO[]) {
  const hasUnread = items.some(
    (message) => message.receiverId === auth.userId && !message.isRead,
  )
  if (!hasUnread) return
  try {
    await markConversationRead(conversationId)
    if (disposed) return
    messages.value = messages.value.map((message) =>
      message.receiverId === auth.userId ? { ...message, isRead: true } : message,
    )
    if (conversation.value) conversation.value.unreadCount = 0
  } catch {
    // 标记已读失败由请求拦截器提示；轮询继续，避免影响会话读取。
  }
}

async function load() {
  state.value = 'loading'
  try {
    const [conversationResult, messageResult] = await Promise.all([
      fetchConversation(conversationId),
      fetchMessages(conversationId, 1, 20),
    ])
    if (disposed) return
    conversation.value = conversationResult
    messages.value = sortMessages(messageResult.items)
    total.value = messageResult.total
    loadedPage.value = 1
    state.value = 'done'
    await markIncomingRead(messageResult.items)
    if (disposed) return
    await scrollToBottom()
    startPolling()
  } catch (e: any) {
    if (disposed) return
    const status = e?.response?.status
    if (status === 403) state.value = '403'
    else if (status === 404) state.value = '404'
    else {
      state.value = 'error'
      errorMsg.value = e?.response?.data?.message || '会话加载失败'
    }
  }
}

async function loadEarlier() {
  if (loadingEarlier.value || !hasEarlier.value) return
  loadingEarlier.value = true
  try {
    const result = await fetchMessages(conversationId, loadedPage.value + 1, 20)
    if (disposed) return
    mergeMessages(result.items)
    total.value = result.total
    loadedPage.value += 1
  } catch {
    // 请求拦截器统一提示。
  } finally {
    loadingEarlier.value = false
  }
}

async function send() {
  const content = draft.value.trim()
  if (!content || sending.value) return
  sending.value = true
  try {
    const sent = await sendMessage(conversationId, content)
    if (disposed) return
    draft.value = ''
    mergeMessages([sent])
    total.value = Math.max(total.value + 1, messages.value.length)
    await scrollToBottom()
  } catch {
    // 请求拦截器统一提示，保留输入内容以便重试。
  } finally {
    sending.value = false
  }
}

async function pollOnce() {
  if (polling.value || state.value !== 'done') return
  if (document.visibilityState === 'hidden') return
  polling.value = true
  try {
    const result = await fetchMessages(conversationId, 1, 20)
    if (disposed) return
    const known = new Set(messages.value.map((message) => message.id))
    const incoming = result.items.filter((message) => !known.has(message.id))
    if (result.total !== total.value) total.value = result.total
    if (incoming.length) {
      mergeMessages(result.items)
      await markIncomingRead(result.items)
      await scrollToBottom()
    }
    pollFailures.value = 0
  } catch (e: any) {
    pollFailures.value += 1
    const status = e?.response?.status
    if (status === 401 || status === 403 || status === 404 || pollFailures.value >= 3) {
      stopPolling()
    }
  } finally {
    polling.value = false
  }
}

function startPolling() {
  stopPolling()
  if (disposed) return
  pollTimer = window.setInterval(pollOnce, 3000)
}

function stopPolling() {
  if (pollTimer !== undefined) {
    window.clearInterval(pollTimer)
    pollTimer = undefined
  }
}

async function scrollToBottom() {
  await nextTick()
  if (messageBox.value) messageBox.value.scrollTop = messageBox.value.scrollHeight
}

onMounted(load)
onBeforeUnmount(() => {
  disposed = true
  stopPolling()
})
</script>

<style scoped>
.chat-detail-page { max-width: 960px; margin: 0 auto; }
.page-head { display: flex; align-items: flex-start; gap: 16px; margin-bottom: 16px; }
.head-main h2 { margin: 0 0 6px; }
.head-main p { margin: 0; color: #909399; font-size: 13px; }
.chat-shell { border: 1px solid #ebeef5; border-radius: 10px; overflow: hidden; background: #fff; }
.message-box {
  height: 500px;
  overflow-y: auto;
  padding: 18px;
  background: #f7f9fc;
  box-sizing: border-box;
}
.earlier { display: flex; justify-content: center; margin-bottom: 12px; }
.message-row { display: flex; flex-direction: column; align-items: flex-start; margin-bottom: 14px; }
.message-row.mine { align-items: flex-end; }
.bubble {
  max-width: 72%;
  padding: 10px 14px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid #e4e7ed;
  color: #303133;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
.message-row.mine .bubble { background: #409eff; border-color: #409eff; color: #fff; }
.message-time { margin-top: 4px; color: #a8abb2; font-size: 12px; }
.composer { display: flex; align-items: flex-end; gap: 12px; padding: 14px; background: #fff; border-top: 1px solid #ebeef5; }
.composer .el-textarea { flex: 1; }
</style>
