export interface ChatCounterpart {
  id: string
  nickname: string | null
}

export interface ConversationVO {
  id: string
  itemId: string
  itemTitle: string | null
  coverUrl: string | null
  counterpart: ChatCounterpart
  lastMessage: string | null
  lastMessageAt: string | null
  unreadCount: number
}

export interface MessageVO {
  id: string
  conversationId: string
  senderId: string
  receiverId: string
  content: string
  isRead: boolean
  createdAt: string
}
