import { request } from './http'
import type {
  GroupChat,
  GroupConversation,
  MessageDetail,
  MessageRow,
} from '../types/interaction'
import type { EntityOption, PageResult } from '../types/organization'

export const interactionApi = {
  mine(params: {
    page: number
    size: number
    keyword?: string
    status?: string
  }) {
    return request<PageResult<MessageRow>>({
      method: 'get',
      url: '/messages/mine',
      params,
    })
  },

  received(params: {
    page: number
    size: number
    keyword?: string
    status?: string
  }) {
    return request<PageResult<MessageRow>>({
      method: 'get',
      url: '/messages/received',
      params,
    })
  },

  teacherOptions(studentId?: number) {
    return request<EntityOption[]>({
      method: 'get',
      url: '/messages/options/teachers',
      params: { studentId },
    })
  },

  groupConversations() {
    return request<GroupConversation[]>({
      method: 'get',
      url: '/messages/groups',
    })
  },

  groupChat(classId: number, limit = 200) {
    return request<GroupChat>({
      method: 'get',
      url: `/messages/groups/${classId}`,
      params: { limit },
    })
  },

  sendGroupMessage(classId: number, data: {
    content?: string
    attachmentIds: number[]
  }) {
    return request<{ id: number }>({
      method: 'post',
      url: `/messages/groups/${classId}`,
      data,
    })
  },

  detail(messageId: number) {
    return request<MessageDetail>({
      method: 'get',
      url: `/messages/${messageId}`,
    })
  },

  create(data: {
    studentId: number
    teacherId: number
    subject: string
    content: string
    attachmentIds: number[]
  }) {
    return request<{ id: number }>({
      method: 'post',
      url: '/messages',
      data,
    })
  },

  markRead(messageId: number) {
    return request<void>({
      method: 'post',
      url: `/messages/${messageId}/read`,
    })
  },

  reply(messageId: number, content: string, attachmentIds: number[] = []) {
    return request<void>({
      method: 'post',
      url: `/messages/${messageId}/replies`,
      data: { content, attachmentIds },
    })
  },

  close(messageId: number) {
    return request<void>({
      method: 'post',
      url: `/messages/${messageId}/close`,
    })
  },
}

