export interface MessageRow {
  id: number
  senderUserId: number
  senderName: string
  senderRole: 'STUDENT' | 'PARENT'
  studentId: number
  studentName: string
  studentNo: string
  className: string
  gradeName: string
  receiverTeacherId: number
  receiverName: string
  subject: string
  content: string
  status: 'UNREAD' | 'READ' | 'REPLIED' | 'CLOSED'
  lastReplyAt?: string
  closedAt?: string
  createdAt: string
  updatedAt: string
  replyCount: number
  lastReplyPreview?: string
  attachments: FileAttachmentInfo[]
}

export interface MessageReply {
  id: number
  replierUserId: number
  replierName: string
  replierRole: 'TEACHER' | 'STUDENT' | 'PARENT'
  content: string
  createdAt: string
  attachments: FileAttachmentInfo[]
}

export interface MessageDetail {
  message: MessageRow
  replies: MessageReply[]
}

export interface GroupConversation {
  classId: number
  gradeName: string
  className: string
  lastMessagePreview?: string
  lastMessageAt?: string
}

export interface GroupMessage {
  id: number
  classId: number
  senderUserId: number
  senderName: string
  senderRole: 'TEACHER' | 'STUDENT' | 'PARENT'
  content: string
  attachments: FileAttachmentInfo[]
  createdAt: string
}

export interface GroupChat {
  conversation: GroupConversation
  messages: GroupMessage[]
}

import type { FileAttachmentInfo } from './notice'

