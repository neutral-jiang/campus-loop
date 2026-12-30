import http from './http'
import type { ConversationVO, MessageVO } from '@/types/chat'
import type { PageResult } from '@/types/review'

/** 以买家身份按商品发起或复用会话。 */
export function createConversation(itemId: string | number) {
  return http.post<ConversationVO>('/conversations', { itemId })
}

/** 当前用户参与的会话，按最后消息时间倒序。 */
export function fetchConversations(page = 1, pageSize = 10) {
  return http.get<PageResult<ConversationVO>>('/conversations', { params: { page, pageSize } })
}

export function fetchConversation(conversationId: string) {
  return http.get<ConversationVO>(`/conversations/${conversationId}`)
}

/** 消息按 created_at、id 倒序（最新在首页）。 */
export function fetchMessages(conversationId: string, page = 1, pageSize = 20) {
  return http.get<PageResult<MessageVO>>(`/conversations/${conversationId}/messages`, {
    params: { page, pageSize },
  })
}

export function sendMessage(conversationId: string, content: string) {
  return http.post<MessageVO>(`/conversations/${conversationId}/messages`, { content })
}

/** GET 不会自动置已读，打开会话后显式调用。 */
export function markConversationRead(conversationId: string) {
  return http.post<{ unreadCount: number }>(`/conversations/${conversationId}/read`)
}
