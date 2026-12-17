export interface UserNotification {
  id: number
  noticeId?: number
  notificationType: string
  title: string
  content: string
  isRead: number
  readAt?: string
  createdAt: string
}
