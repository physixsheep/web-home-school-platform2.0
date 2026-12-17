import { request } from './http'
import type { UserNotification } from '../types/notification'
import type { PageResult } from '../types/organization'

export const notificationApi = {
  mine(page = 1, size = 10) {
    return request<PageResult<UserNotification>>({
      method: 'get',
      url: '/notifications/my',
      params: { page, size },
    })
  },

  unreadCount() {
    return request<number>({
      method: 'get',
      url: '/notifications/unread-count',
    })
  },

  markRead(notificationId: number) {
    return request<void>({
      method: 'post',
      url: `/notifications/${notificationId}/read`,
    })
  },

  markAllRead() {
    return request<void>({
      method: 'post',
      url: '/notifications/read-all',
    })
  },
}
